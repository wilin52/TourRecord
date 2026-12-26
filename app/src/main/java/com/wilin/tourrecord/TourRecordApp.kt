package com.wilin.tourrecord

import android.app.Application
import com.wilin.tourrecord.data.amap.AmapPrivacy

class TourRecordApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // 仅在用户已同意时恢复高德 SDK 的隐私合规状态。
        AmapPrivacy.applyIfAgreed(this)
    }
}
