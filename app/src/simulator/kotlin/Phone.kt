package com.petouha.xilek.simulator

import java.io.File
import java.util.Properties
import org.robolectric.annotation.Config
import org.robolectric.pluginapi.config.GlobalConfigProvider

/** What the simulated phone keeps between two runs, next to the data of the app. */
internal object Phone {
    val data = File(System.getProperty("xilek.data")).apply { mkdirs() }
    private val file = File(data, "phone.properties")

    var dark: Boolean
        get() = Properties().apply { if (file.exists()) file.inputStream().use(::load) }.getProperty("dark").toBoolean()
        set(value) = file.outputStream().use { Properties().apply { setProperty("dark", "$value") }.store(it, null) }
}

/** The simulator's default screen is that of a phone from 2010. */
class PhoneScreen : GlobalConfigProvider {
    override fun get(): Config {
        val night = if (Phone.dark) "night" else "notnight"
        return Config.Builder().setQualifiers("fr-rFR-w412dp-h860dp-$night-mdpi").build()
    }
}
