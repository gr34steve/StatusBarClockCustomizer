package com.example.statusbarclockcustomizer

import android.app.Application
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.concurrent.Volatile

/**
 * Application object for the module's launcher/Settings UI.
 *
 * XposedServiceHelper receives the LSPosed service binder through the XposedProvider
 * declared by the libxposed service library. It is only used by the app UI; SystemUI
 * loads MainModule instead.
 */
class StatusBarClockApp : Application(), XposedServiceHelper.OnServiceListener {

    companion object {
        @Volatile
        var service: XposedService? = null
            private set

        private val listeners = CopyOnWriteArraySet<ServiceStateListener>()

        fun addServiceStateListener(listener: ServiceStateListener, notifyImmediately: Boolean) {
            listeners.add(listener)
            if (notifyImmediately) {
                dispatch(listener, service)
            }
        }

        fun removeServiceStateListener(listener: ServiceStateListener) {
            listeners.remove(listener)
        }

        private fun dispatch(listener: ServiceStateListener, current: XposedService?) {
            if (listeners.contains(listener)) {
                listener.onServiceStateChanged(current)
            }
        }

        private fun notifyServiceStateChanged(current: XposedService?) {
            for (listener in listeners) {
                dispatch(listener, current)
            }
        }
    }

    interface ServiceStateListener {
        fun onServiceStateChanged(service: XposedService?)
    }

    override fun onCreate() {
        super.onCreate()
        XposedServiceHelper.registerListener(this)
    }

    override fun onServiceBind(service: XposedService) {
        Companion.service = service
        notifyServiceStateChanged(service)
    }

    override fun onServiceDied(service: XposedService) {
        if (Companion.service === service) {
            Companion.service = null
        }
        notifyServiceStateChanged(Companion.service)
    }
}
