package dev.dsfish.blocker.ui

import android.app.Application
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper

object ServiceBridge {
    @Volatile
    var service: XposedService? = null
        private set

    fun init(app: Application) {
        runCatching {
            XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
                override fun onServiceBind(service: XposedService) {
                    this@ServiceBridge.service = service
                }

                override fun onServiceDied(service: XposedService) {
                    if (this@ServiceBridge.service === service) {
                        this@ServiceBridge.service = null
                    }
                }
            })
        }
    }
}

class DsFishApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ServiceBridge.init(this)
    }
}
