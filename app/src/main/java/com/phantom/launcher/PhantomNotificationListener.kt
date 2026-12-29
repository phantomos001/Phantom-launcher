package com.phantom.launcher

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class PhantomNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        instance = this
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance === this) instance = null
    }

    companion object {
        var instance: PhantomNotificationListener? = null
    }
}
