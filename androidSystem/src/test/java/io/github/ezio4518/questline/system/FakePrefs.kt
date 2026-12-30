package io.github.ezio4518.questline.system

import android.content.SharedPreferences
import android.content.SharedPreferences.OnSharedPreferenceChangeListener

/** A file that only holds texts. */
internal class FakePrefs(val texts: MutableMap<String, String> = mutableMapOf()) :
    SharedPreferences {
    override fun getString(key: String, defValue: String?): String? = texts[key] ?: defValue

    override fun getAll(): Map<String, *> = texts

    override fun contains(key: String): Boolean = key in texts

    override fun edit(): SharedPreferences.Editor = Edit()

    override fun getStringSet(key: String, defValues: Set<String>?) = onlyTexts()

    override fun getInt(key: String, defValue: Int) = onlyTexts()

    override fun getLong(key: String, defValue: Long) = onlyTexts()

    override fun getFloat(key: String, defValue: Float) = onlyTexts()

    override fun getBoolean(key: String, defValue: Boolean) = onlyTexts()

    override fun registerOnSharedPreferenceChangeListener(
        listener: OnSharedPreferenceChangeListener
    ) = onlyTexts()

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: OnSharedPreferenceChangeListener
    ) = onlyTexts()

    private inner class Edit : SharedPreferences.Editor {
        private val changes = mutableMapOf<String, String?>()

        override fun putString(key: String, value: String?) = apply { changes[key] = value }

        override fun remove(key: String) = putString(key, null)

        override fun commit(): Boolean {
            for ((key, value) in changes) if (value == null) texts -= key else texts[key] = value
            return true
        }

        override fun apply() {
            commit()
        }

        override fun clear() = onlyTexts()

        override fun putStringSet(key: String, values: Set<String>?) = onlyTexts()

        override fun putInt(key: String, value: Int) = onlyTexts()

        override fun putLong(key: String, value: Long) = onlyTexts()

        override fun putFloat(key: String, value: Float) = onlyTexts()

        override fun putBoolean(key: String, value: Boolean) = onlyTexts()
    }

    private fun onlyTexts(): Nothing = error("This file only holds texts")
}
