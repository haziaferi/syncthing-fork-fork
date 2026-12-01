package com.nutomic.syncthingandroid.backup.ui

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RestorePasswordTest {

    // SPEC:auto-config-backup:R17
    @Test
    fun keep_enteredPasswordWhenNoneSet() {
        assertThat(RestorePassword.keep("secret", "")).isEqualTo("secret")
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun keep_existingPasswordOverEntered() {
        assertThat(RestorePassword.keep("secret", "old")).isEqualTo("old")
        assertThat(RestorePassword.keep("", "old")).isEqualTo("old")
        assertThat(RestorePassword.keep(null, "old")).isEqualTo("old")
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun keep_noneWhenNothingSetOrEntered() {
        assertThat(RestorePassword.keep("", "")).isEmpty()
        assertThat(RestorePassword.keep(null, "")).isEmpty()
    }
}
