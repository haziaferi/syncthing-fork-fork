# Run-condition network detection spec

Scope: how the app detects the network it is on, and when it starts, stops, pauses or resumes Syncthing because of it, in the haziaferi/syncthing-fork-fork build of Syncthing-Fork.

History: `SPEC-history.md`, one line per change. It is never a source of current rules.

Kinds: O owner rule · D decided · I inherited · A assumed · Q open.

## Rule index

| ID | Name | Section |
|---|---|---|
| D-R01 | Jobs and how often | 1. Purpose and jobs |
| D-R02 | Scope | 1. Purpose and jobs |
| D-R03 | Network callbacks | 2. Detecting changes |
| D-R04 | Re-check without a callback | 2. Detecting changes |
| D-R05 | Network snapshot | 3. Reading the network |
| D-R06 | Physical networks stay visible under a VPN | 3. Reading the network |
| D-R07 | Which network counts | 3. Reading the network |
| D-R08 | Metered, roaming and Wi-Fi name | 3. Reading the network |
| D-R09 | Stop delay | 4. Acting on the decision |
| D-R10 | Explanation of the decision | 4. Acting on the decision |
| D-R13 | Test plan | 5. Test plan |
| D-R11 | Charging detection | Out of scope |
| D-R12 | Sharing a hotspot | Out of scope |

## Glossary

| Term | Meaning |
|---|---|
| run conditions | the user's settings that decide when Syncthing runs, in Settings and per folder or device, evaluated by `RunConditionEvaluator` |
| decision | the result of evaluating the run conditions: run or not, with the reasons shown in the app |
| per-object conditions | a folder's or device's own run conditions, `RunConditionEvaluator.checkObjectConditions()` |
| network snapshot | what the app knows about the connected networks at one moment, passed to the evaluator as `DeviceConditions` |
| default network | the network Android sends internet traffic through, `ConnectivityManager.getActiveNetwork()` |
| physical network | a connected network that is not a VPN |
| validated | a network Android has confirmed reaches the internet, `NET_CAPABILITY_VALIDATED` |
| stop delay | the time conditions must stay unmet before Syncthing stops or an object pauses (R09) |

## 1. Purpose and jobs

Before this spec (at `71fca13c`) the app learned about network changes from the `CONNECTIVITY_ACTION` broadcast and read one network, the active one, through `getActiveNetworkInfo()`. Both are deprecated since Android 9 and 10. Upstream users reported Wi-Fi wrongly seen as metered (researchxxl/syncthing-android#350) and wired Ethernet not recognised (#123), and on newer Android versions the app read a VPN's metered state in place of that of the Wi-Fi beneath it. This spec replaced how the network is detected. The decision logic (`RunConditionEvaluator`) keeps its order and its other inputs.

### D-R01 · Jobs and how often

**Rule:** The rewrite serves the jobs below.

**Values:**

| Job | Who | How often | Done when |
|---|---|---|---|
| As a user who restricts Syncthing to Wi-Fi, unmetered Wi-Fi or non-roaming data, I never pay for data I disallowed | users with metered or limited mobile data | on every network change | Syncthing never runs over a network the conditions disallow, beyond the stop delay |
| As a user, Syncthing starts by itself as soon as I reach an allowed network | every user with network conditions | several times a day | Syncthing starts within seconds of the allowed network connecting |
| As a user with a VPN, the conditions see the network my VPN runs over | users of an always-on or app VPN | continuously | a VPN over Wi-Fi counts as that Wi-Fi |

**Evidence:** researchxxl/syncthing-android#350 and #123, read 2026-12-25. #405, about Wi-Fi changes that went unnoticed until battery saver was toggled, was read 2026-11-24 and has since been deleted upstream; a comment of 2026-08-30 on #350 reports the same workaround. #345 no longer counts: its reporter closed it after changing the Wi-Fi's own metered setting.

**Acceptance:** none: the jobs are checked through R03 to R13.

**Since:** 2026-11-24 · builder · own words

### D-R02 · Scope

**Rule:** The rewrite changes network detection only: Wi-Fi, mobile data, Ethernet, VPN, metered, roaming and the Wi-Fi name. Charging, power saving, the time schedule, Android's auto-sync toggle, and the order in which the evaluator checks conditions stay as they are.

**Why:** The reported faults are in network detection. The only charging report (#58, Xiaomi) was Android itself returning a stale battery state, gone after the reporter cleared a Xiaomi power app's data and rebooted, and no OnePlus charging fault is on record.

**Acceptance:** none: a scope decision, visible in the pull request's diff.

**Not:** Reworking charging detection: it would not help when the OS reports the wrong state, as in #58.

**Since:** 2026-11-24 · owner · agreed rewording

## 2. Detecting changes

### D-R03 · Network callbacks

**Rule:** The run-condition monitor learns about network changes from a `ConnectivityManager.NetworkCallback` registered for every network and, from API 24, one registered for the default network, from the moment it is created until `shutdown()`; nothing listens for `CONNECTIVITY_ACTION`. A callback rebuilds the network snapshot and re-evaluates the decision on the main thread.

**Why:** `CONNECTIVITY_ACTION` is deprecated and, by a user report since deleted (R01), not always delivered to a running app; callbacks report each network's own changes, including its metered state. Which network carries the traffic decides Wi-Fi (R07), and Android can move the traffic from a Wi-Fi that stays connected and validated to mobile data without changing any network's capabilities: only the default-network callback reports that move.

**Evidence:** `NetworkCallback` and `registerNetworkCallback(NetworkRequest, NetworkCallback)` exist from API 21, below the app's `minSdk` 23 (`gradle/libs.versions.toml:5`).

**Acceptance:** A unit test creates the monitor, makes a Wi-Fi network appear through the callback, and sees the decision change; a switch of the default network alone re-evaluates; after `shutdown()` both callbacks are unregistered.

**Since:** 2026-12-06 · owner · a callback for the default network reports a switch of the network that carries the traffic

### D-R04 · Re-check without a callback

**Rule:** While the monitor exists, it also re-evaluates the decision when the screen turns on, and after 15 minutes of awake time since the last evaluation. Time the device spends in deep sleep does not count toward the 15 minutes.

**Why:** A vendor that drops callbacks would otherwise leave the decision wrong until something else changes. The screen-on check covers a wake the user causes; the timed check covers a phone left awake.

**Acceptance:** A unit test advances the clock 15 minutes after an evaluation and sees a new evaluation, and sees one when a screen-on broadcast arrives.

**Not:** Callbacks only: a missed callback leaves the state wrong with no limit. A wake-up alarm every 15 minutes: it would wake a sleeping phone only to re-check, at a cost in battery.

**Since:** 2026-11-25 · owner · agreed rewording

## 3. Reading the network

### D-R05 · Network snapshot

**Rule:** The snapshot holds every connected physical network with its kind and its capabilities, and which of them is the default network. VPN networks are left out: the conditions judge the physical networks a VPN runs over. A network's kind follows the table.

**Values:**

| Transport of the network | Kind |
|---|---|
| `TRANSPORT_WIFI` | Wi-Fi |
| `TRANSPORT_ETHERNET` | Ethernet |
| `TRANSPORT_CELLULAR`, `TRANSPORT_BLUETOOTH` | mobile |
| `TRANSPORT_VPN` | left out |
| anything else | other |

**Evidence:** `getActiveNetwork()`, which the tracker uses to find the default network, returns the VPN while one is on, as the device run in R06 saw. The code before this spec had no case for `TYPE_VPN`, but it read `getActiveNetworkInfo()`, which names the network beneath the VPN.

**Acceptance:** A unit test with a VPN and a Wi-Fi network connected builds a snapshot with only the Wi-Fi, and the decision under "Run on Wi-Fi" is to run.

**Not:** A VPN as its own kind: Syncthing would run over a VPN only when no network kind is restricted.

**Since:** 2026-11-24 · owner · agreed rewording

### D-R06 · Physical networks stay visible under a VPN

**Rule:** With a VPN active, Android still reports the physical networks beneath it with their own transports and capabilities, so the snapshot holds them. The VPN's own network carries `TRANSPORT_VPN`, often together with the transport it runs over, and is left out by that flag.

**Evidence:** OnePlus A6013, Android 11 (API 30), Tor VPN over Wi-Fi, 2026-11-25: the default network was the VPN (`WIFI|VPN`). The snapshot held the Wi-Fi, validated and unmetered, and Syncthing kept running under "Wi-Fi only". Wi-Fi off stopped it after 10.7 s, and Wi-Fi on restarted it after 4.8 s, with the VPN still up. The log files are not in the repository. Not checked: API 23–29 and 31+ with a VPN.

**Acceptance:** In the device run, a VPN over Wi-Fi leaves the Wi-Fi network in the snapshot with its metered state.

**Since:** 2026-11-25 · builder · own words

### D-R07 · Which network counts

**Rule:** The conditions see Wi-Fi, mobile data or Ethernet by the network that carries the traffic, as the table says: the default network, or with a VPN the physical network it runs over (R06). Flight mode means no physical network is connected.

**Why:** Syncthing's relays, global discovery and remote devices go over the network that carries the traffic. A Wi-Fi beside it, validated or not, does not stop mobile data being used, so it cannot count under "Wi-Fi only". A Wi-Fi without internet that carries the traffic, as on a local-only network the user chose to stay on, sends nothing over mobile data, so it counts and LAN sync runs, whatever background mobile network Android keeps up.

**Values:**

| Situation | Counts as |
|---|---|
| a Wi-Fi carries the traffic, validated or not | Wi-Fi |
| mobile data carries the traffic, and a Wi-Fi without internet is connected | mobile data; the Wi-Fi does not count, with its own reason in the explanation |
| mobile data carries the traffic, and a validated Wi-Fi is connected | mobile data; the Wi-Fi does not count |
| Ethernet carries the traffic | Wi-Fi, unmetered |
| mobile data carries the traffic, with no Wi-Fi | mobile data |
| no physical network | flight mode |

**Acceptance:** Unit tests for each row, for the whole-app decision and for per-object conditions.

**Not:** Any connected Wi-Fi counts: under "Wi-Fi only", relays would use mobile data. A Wi-Fi without internet counts only with no mobile network connected: Android keeps a mobile network up in the background on many phones, so a local-only Wi-Fi the user chose to stay on would stop syncing (found 2026-12-06, comparing with upstream, which judged the default network). When mobile data carries the traffic and is allowed, the mobile route runs first, so the Wi-Fi need not count.

**Since:** 2026-12-06 · owner · the network that carries the traffic decides

### D-R08 · Metered, roaming and Wi-Fi name

**Rule:** Metered, roaming and the Wi-Fi name are read from the network that counts (R07), as the table says. A missing location permission still hides the name and gives the existing "location unavailable" reason; location that is on but allowed only while the app is open has its own reason (ui-design R21). Coming back to the Run conditions screen reads a hidden name again, as opening the app does.

**Why:** `isActiveNetworkMetered()` describes the default network, which is not the Wi-Fi when a VPN or mobile data carries the traffic (#350).

**Values:**

| Input | Read from |
|---|---|
| metered | that Wi-Fi network's own `NET_CAPABILITY_NOT_METERED` |
| roaming | the mobile network that counts |
| Wi-Fi name, API 31 and later | that Wi-Fi network's `NetworkCapabilities` transport info |
| Wi-Fi name, API 23 to 30 | `WifiManager.getConnectionInfo()` |
| Wi-Fi name, Ethernet carrying the traffic | none: the Wi-Fi list does not apply, and Ethernet runs |

**Acceptance:** Unit tests: an unmetered Wi-Fi with a metered default network runs under "unmetered Wi-Fi only"; a metered Wi-Fi does not; a whitelisted name runs, and a hidden name gives the location reason; Ethernet runs with the Wi-Fi list on, for the whole app and for a folder's or device's own list.

**Since:** 2026-12-26 · builder · location allowed only while the app is open has its own reason

## 4. Acting on the decision

### D-R09 · Stop delay

**Rule:** Starting Syncthing and resuming a folder or device happen as soon as the conditions are met. Stopping Syncthing and pausing a folder or device happen only once the conditions have stayed unmet for 10 seconds; if they are met again within that time, nothing stops. The user's force-stop button and the end of a time-schedule window act at once, and a folder's or device's wait ends when Syncthing stops.

**Why:** Wi-Fi roaming and mobile handovers drop a network for a moment, and each drop would restart Syncthing or pause folders. The time schedule reschedules its next window from an immediate stop, so holding it would start the next window late.

**Acceptance:** Unit tests: the network drops for 5 seconds and returns, and Syncthing keeps running with folders unpaused; it drops for 11 seconds, and Syncthing stops; force-stop and a time-window end stop at once; a folder's wait is not carried over a stop.

**Not:** Stopping at once: each brief drop restarts Syncthing.

**Since:** 2026-11-25 · owner · agreed rewording

### D-R10 · Explanation of the decision

**Rule:** The explanation keeps its existing reasons and adds one for a Wi-Fi without internet that does not count (R07). Its words are the ones the ui-design spec sets for reasons (section 4, Reasons).

**Acceptance:** A unit test for R07's second row finds the new reason in the decision.

**Since:** 2026-11-27 · owner · wording from the ui-design spec

## 5. Test plan

### D-R13 · Test plan

**Rule:** Each level below passes before the pull request is merged.

**Values:**

| Level | Covers | Rules | Runs |
|---|---|---|---|
| Unit (Robolectric), at API 37 and, for the tracker's older paths, API 24 and 30 | callbacks, re-check, snapshot, which network counts, metered, roaming, name, stop delay, explanation | R03 R04 R05 R07 R08 R09 R10 | every commit, in CI's `testDebugUnitTest` |
| Owner's phones without SIM (OnePlus LE2123 Android 14, A6013 Android 11), `.debug` build from CI beside the release | Wi-Fi off and on, a short drop, metered toggle, VPN over Wi-Fi | R03 R06 R08 R09 | once before merge |

**Acceptance:** CI's Build / Build Debug check passes on the pull request, and the phone runs are logged in the plan's progress section.

**Not:** Emulator runs: the emulators do not start on the build host (they exit after the hypervisor starts). Mobile data checks on a device: the phones have no SIM, so the handover and Wi-Fi-without-internet-plus-mobile rows rest on unit tests.

**Since:** 2026-11-25 · owner · agreed rewording

## Acceptance list

- R03 · Network callbacks: A unit test creates the monitor, makes a Wi-Fi network appear through the callback, and sees the decision change; a switch of the default network alone re-evaluates; after `shutdown()` both callbacks are unregistered.
- R04 · Re-check without a callback: A unit test advances the clock 15 minutes after an evaluation and sees a new evaluation, and sees one when a screen-on broadcast arrives.
- R05 · Network snapshot: A unit test with a VPN and a Wi-Fi network connected builds a snapshot with only the Wi-Fi, and the decision under "Run on Wi-Fi" is to run.
- R06 · Physical networks stay visible under a VPN: In the device run, a VPN over Wi-Fi leaves the Wi-Fi network in the snapshot with its metered state.
- R07 · Which network counts: Unit tests for each row, for the whole-app decision and for per-object conditions.
- R08 · Metered, roaming and Wi-Fi name: Unit tests: an unmetered Wi-Fi with a metered default network runs under "unmetered Wi-Fi only"; a metered Wi-Fi does not; a whitelisted name runs, and a hidden name gives the location reason; Ethernet runs with the Wi-Fi list on, for the whole app and for a folder's or device's own list.
- R09 · Stop delay: Unit tests: the network drops for 5 seconds and returns, and Syncthing keeps running with folders unpaused; it drops for 11 seconds, and Syncthing stops; force-stop and a time-window end stop at once; a folder's wait is not carried over a stop.
- R10 · Explanation of the decision: A unit test for R07's second row finds the new reason in the decision.
- R13 · Test plan: CI's Build / Build Debug check passes on the pull request, and the phone runs are logged in the plan's progress section.

## Out of scope

### D-R11 · Charging detection

**Rule:** Charging detection keeps its current code and receivers.

**Why:** The only report (#58) was Android returning a stale battery state; the app read it correctly.

**Acceptance:** none: a scope boundary, held by R02.

**Since:** 2026-11-24 · owner · agreed rewording

### D-R12 · Sharing a hotspot

**Rule:** The phone sharing its own hotspot is not a Wi-Fi connection for the run conditions; only networks the phone joins count.

**Why:** A shared hotspot is not a network the phone connects to, and Android reports no Wi-Fi network for it.

**Acceptance:** none: a scope boundary.

**Since:** 2026-11-24 · builder · own words
