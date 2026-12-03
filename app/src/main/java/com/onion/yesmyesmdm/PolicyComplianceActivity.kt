package com.onion.yesmyesmdm

import android.app.Activity
import android.os.Bundle

/** Final step of QR / enterprise provisioning. Grants the app's own runtime permissions. */
class PolicyComplianceActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        OwnerSetup.grantRuntimePermissions(this)
        setResult(RESULT_OK)
        finish()
    }
}
