package com.wilin.tourrecord.data.amap

import android.content.Context
import com.amap.api.maps.MapsInitializer
import com.amap.api.services.core.ServiceSettings
import com.wilin.tourrecord.BuildConfig

/** 高德 Key 是否已配置。Key 由 local.properties 在构建时注入 BuildConfig。 */
object AmapConfig {
    val apiKey: String
        get() = BuildConfig.AMAP_API_KEY.trim()

    val isConfigured: Boolean
        get() = apiKey.isNotEmpty() && !apiKey.contains("YOUR_", ignoreCase = true)
}

/**
 * 高德 SDK 的隐私合规调用。
 *
 * 只有用户同意后才允许创建地图/发起逆地理编码；同意状态持久化在
 * SharedPreferences 中，并在 Application 启动时恢复。
 */
object AmapPrivacy {
    private const val PREFS = "amap_privacy"
    private const val KEY_AGREED = "agreed"

    fun isAgreed(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_AGREED, false)

    fun setAgreed(context: Context, agreed: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AGREED, agreed)
            .apply()
    }

    /** 必须在创建 MapView、GeocodeSearch 之前调用。 */
    fun applySdkPrivacy(context: Context) {
        runCatching {
            MapsInitializer.updatePrivacyShow(context.applicationContext, true, true)
            MapsInitializer.updatePrivacyAgree(context.applicationContext, true)
            ServiceSettings.updatePrivacyShow(context.applicationContext, true, true)
            ServiceSettings.updatePrivacyAgree(context.applicationContext, true)
        }
    }

    fun applyIfAgreed(context: Context) {
        if (isAgreed(context)) applySdkPrivacy(context)
    }
}
