package com.nutomic.syncthingandroid.service;

import androidx.annotation.Nullable;

import com.google.common.collect.ImmutableMap;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.nutomic.syncthingandroid.model.Config;

import java.util.Map;

/**
 * Builds the config the app posts to Syncthing (fork).
 *
 * Syncthing takes a posted config as the whole config and gives every setting missing in it the
 * default, while the app's models know only part of the settings. So what the app changed in its
 * model is laid over the JSON Syncthing sent, and everything else goes back as it came.
 */
final class ConfigMerge {

    /** Lists whose entries are matched by an ID: the key of the list, the key of the ID. */
    private static final Map<String, String> ID_KEYS = ImmutableMap.of(
            "folders", "id",
            "devices", "deviceID");

    private final Gson mGson;

    /** Writes a model's null fields too, to tell them from entries that were taken out of a map. */
    private final Gson mGsonWithNulls;

    ConfigMerge(Gson gson) {
        mGson = gson;
        mGsonWithNulls = gson.newBuilder().serializeNulls().create();
    }

    /**
     * @param received The config as Syncthing sent it, null if there is no copy.
     * @param config   The model read from it, with the app's changes.
     */
    String merge(@Nullable String received, Config config) {
        if (received == null) {
            return mGson.toJson(config);
        }
        JsonObject result = JsonParser.parseString(received).getAsJsonObject();
        apply(result, toTree(mGson.fromJson(received, Config.class)), toTree(config));
        return result.toString();
    }

    private JsonObject toTree(Config config) {
        return mGsonWithNulls.toJsonTree(config).getAsJsonObject();
    }

    /** Lays the difference between two states of the same model over the JSON it was read from. */
    private void apply(JsonObject target, JsonObject before, JsonObject after) {
        for (String key : before.keySet()) {
            if (!after.has(key)) {
                target.remove(key);
            }
        }
        for (Map.Entry<String, JsonElement> entry : after.entrySet()) {
            String key = entry.getKey();
            JsonElement is = entry.getValue();
            JsonElement was = before.get(key);
            if (is.isJsonNull() || is.equals(was)) {
                // The model has no value for it, or the app did not change it.
                continue;
            }
            JsonElement old = target.get(key);
            if (is.isJsonObject() && was instanceof JsonObject && old instanceof JsonObject) {
                apply((JsonObject) old, (JsonObject) was, (JsonObject) is);
            } else if (ID_KEYS.containsKey(key)
                    && is.isJsonArray() && was instanceof JsonArray && old instanceof JsonArray) {
                target.add(key, applyById((JsonArray) old, (JsonArray) was, (JsonArray) is, ID_KEYS.get(key)));
            } else {
                target.add(key, withoutNulls(is));
            }
        }
    }

    /** The entries and their order are the model's; an entry Syncthing sent keeps its unknown settings. */
    private JsonArray applyById(JsonArray target, JsonArray before, JsonArray after, String idKey) {
        JsonArray result = new JsonArray();
        for (JsonElement is : after) {
            JsonObject old = findById(target, idKey, is);
            JsonObject was = findById(before, idKey, is);
            if (old != null && was != null) {
                apply(old, was, is.getAsJsonObject());
                result.add(old);
            } else {
                result.add(withoutNulls(is));
            }
        }
        return result;
    }

    @Nullable
    private static JsonObject findById(JsonArray list, String idKey, JsonElement wanted) {
        JsonElement id = wanted.isJsonObject() ? wanted.getAsJsonObject().get(idKey) : null;
        for (JsonElement entry : list) {
            if (id != null && entry.isJsonObject() && id.equals(entry.getAsJsonObject().get(idKey))) {
                return entry.getAsJsonObject();
            }
        }
        return null;
    }

    private JsonElement withoutNulls(JsonElement element) {
        return mGson.toJsonTree(element);
    }
}
