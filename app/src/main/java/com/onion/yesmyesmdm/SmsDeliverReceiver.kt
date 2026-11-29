package com.onion.yesmyesmdm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/** Required for default SMS app role (SMS_DELIVER). Forwards to same path as SMS_RECEIVED. */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        // Re-broadcast handling is done by SmsReceiver on SMS_RECEIVED for most devices.
    }
}
