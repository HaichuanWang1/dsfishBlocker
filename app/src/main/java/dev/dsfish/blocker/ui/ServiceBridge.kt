package dev.dsfish.blocker.ui

import android.app.Application
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import java.util.concurrent.CopyOnWriteArrayList

object ServiceBridge {
    @Volatile
    var service: XposedService? = null
        private set

    private val listeners = CopyOnWriteArrayList<(XposedService?) -> Unit>()

    fun init(app: Application) {
        runCatching {
            XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
                override fun onServiceBind(service: XposedService) {
                    this@ServiceBridge.service = service
                    notifyListeners(service)
                }

                override fun onServiceDied(service: XposedService) {
                    if (this@ServiceBridge.service === service) {
                        this@ServiceBridge.service = null
                    }
                    notifyListeners(null)
                }
            })
        }
    }

    fun addListener(listener: (XposedService?) -> Unit) {
        listeners += listener
        listener(service)
    }

    fun removeListener(listener: (XposedService?) -> Unit) {
        listeners -= listener
    }

    private fun notifyListeners(service: XposedService?) {
        listeners.forEach { runCatching { it(service) } }
    }
}

class DsFishApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ServiceBridge.init(this)
    }
}
