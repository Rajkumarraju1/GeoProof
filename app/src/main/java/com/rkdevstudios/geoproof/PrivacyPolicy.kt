package com.rkdevstudios.geoproof

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Store listing and in-app disclosure. Kept in one place so the Play listing, the
 * settings screen and the app's info button can never drift apart.
 */
const val PRIVACY_POLICY_URL = "https://geoproof-privacy-gfwlpi-preview.freebuff.site"

/** Opens the privacy policy in the device browser. */
fun Context.openPrivacyPolicy() {
    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL)))
}
