package org.cismypa.gpxlink

import android.content.Context
import android.preference.PreferenceManager
import com.facebook.ads.AdSettings
import com.iab.gpp.encoder.GppModel
import com.iab.gpp.encoder.section.UsNat

internal object MetaAdsPrivacy {
    private const val GPP_SECTION_IDS_KEY = "IABGPP_GppSID"
    private const val GPP_STRING_KEY = "IABGPP_HDR_GppString"

    @Suppress("DEPRECATION")
    fun applyUmpChoices(context: Context) {
        val preferences = PreferenceManager.getDefaultSharedPreferences(context)
        val optedOut =
            hasUsPrivacyOptOut(
                preferences.getString(GPP_SECTION_IDS_KEY, null),
                preferences.getString(GPP_STRING_KEY, null),
            )
        if (optedOut) {
            AdSettings.setDataProcessingOptions(arrayOf("LDU"), 0, 0)
        } else {
            AdSettings.setDataProcessingOptions(emptyArray())
        }
    }

    fun hasUsPrivacyOptOut(sectionIds: String?, gppString: String?): Boolean {
        val sections = sectionIds?.split('_') ?: return false
        if (UsNat.ID.toString() !in sections) return false

        return try {
            val model = GppModel(gppString ?: return true)
            if (UsNat.ID !in model.sectionIds) return true
            val usNational = model.usNatSection
            usNational.saleOptOut == 1 ||
                usNational.sharingOptOut == 1 ||
                usNational.targetedAdvertisingOptOut == 1 ||
                usNational.gpc == true
        } catch (_: RuntimeException) {
            // If UMP says a US choice exists but the string cannot be decoded, apply LDU rather
            // than risk sending an unrestricted Meta request.
            true
        }
    }
}
