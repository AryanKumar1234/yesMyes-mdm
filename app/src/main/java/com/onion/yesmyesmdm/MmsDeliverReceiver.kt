package com.onion.yesmyesmdm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class MmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Required for default-SMS role; MMS body handled elsewhere if needed.
    }
}
