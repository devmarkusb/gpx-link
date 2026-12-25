package org.cismypa.gpxlink

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetaAdsPrivacyTest {
    @Test
    fun enablesLimitedDataUseWhenAnyUsNationalOptOutIsSet() {
        assertTrue(MetaAdsPrivacy.hasUsPrivacyOptOut("7", "DBABL~BVQQAAAAAg"))
        assertTrue(MetaAdsPrivacy.hasUsPrivacyOptOut("7", "DBABL~BVQEAAAAAg"))
        assertTrue(MetaAdsPrivacy.hasUsPrivacyOptOut("7", "DBABL~BVQBAAAAAg"))
    }

    @Test
    fun doesNotEnableLimitedDataUseWhenUserDidNotOptOut() {
        assertFalse(MetaAdsPrivacy.hasUsPrivacyOptOut("7", "DBABL~BVQqAAAAAg"))
    }

    @Test
    fun enablesLimitedDataUseForGlobalPrivacyControl() {
        assertTrue(MetaAdsPrivacy.hasUsPrivacyOptOut("7", "DBABL~CVVVkkkkkpFY.YA"))
    }

    @Test
    fun ignoresUsNationalDataWhenSectionIsNotApplicable() {
        assertFalse(MetaAdsPrivacy.hasUsPrivacyOptOut("6", "DBABL~BVQVAAAAAg"))
    }

    @Test
    fun failsClosedWhenAnApplicableUsSignalCannotBeDecoded() {
        assertTrue(MetaAdsPrivacy.hasUsPrivacyOptOut("7", "invalid"))
        assertTrue(MetaAdsPrivacy.hasUsPrivacyOptOut("7", null))
    }
}
