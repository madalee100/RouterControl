/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain.parental

enum class FamilyShieldProvider(
    val displayNameEn: String,
    val displayNameAr: String,
    val primaryDns: String,
    val secondaryDns: String,
    val blocksAds: Boolean,
    val enforcesSafeSearch: Boolean
) {
    CLOUDFLARE_FAMILY(
        displayNameEn = "Cloudflare Family (Fastest)",
        displayNameAr = "Cloudflare العائلي (الأسرع)",
        primaryDns = "1.1.1.3",
        secondaryDns = "1.0.0.3",
        blocksAds = false,
        enforcesSafeSearch = false
    ),
    ADGUARD_FAMILY(
        displayNameEn = "AdGuard Family (Adult + Ads + SafeSearch)",
        displayNameAr = "AdGuard العائلي (حجب بالغين + إعلانات + SafeSearch)",
        primaryDns = "94.140.14.15",
        secondaryDns = "94.140.15.16",
        blocksAds = true,
        enforcesSafeSearch = true
    ),
    CLEANBROWSING_FAMILY(
        displayNameEn = "CleanBrowsing Strict Family",
        displayNameAr = "CleanBrowsing حماية عائلة صارمة",
        primaryDns = "185.228.168.168",
        secondaryDns = "185.228.169.168",
        blocksAds = false,
        enforcesSafeSearch = true
    ),
    OPENDNS_FAMILY(
        displayNameEn = "OpenDNS FamilyShield",
        displayNameAr = "OpenDNS حماية العائلة",
        primaryDns = "208.67.222.123",
        secondaryDns = "208.67.220.123",
        blocksAds = false,
        enforcesSafeSearch = false
    )
}

data class AdultContentShieldState(
    val isEnabled: Boolean = false,
    val provider: FamilyShieldProvider = FamilyShieldProvider.ADGUARD_FAMILY,
    val activePrimaryDns: String = "1.1.1.1",
    val activeSecondaryDns: String = "1.0.0.1",
    val statusNoteEn: String = "",
    val statusNoteAr: String = "",
    val needsDeviceRefresh: Boolean = false
)

/**
 * 100% Offline Family Shield controller that configures trusted adult-blocking DNS
 * on the router (with instant restore to standard DNS when turned off).
 */
class AdultContentShieldEngine {

    fun resolveDnsPair(enabled: Boolean, provider: FamilyShieldProvider): Pair<String, String> {
        return if (enabled) {
            provider.primaryDns to provider.secondaryDns
        } else {
            STANDARD_PRIMARY_DNS to STANDARD_SECONDARY_DNS
        }
    }

    fun buildState(
        enabled: Boolean,
        provider: FamilyShieldProvider,
        appliedNatively: Boolean,
        needsDeviceRefresh: Boolean = false
    ): AdultContentShieldState {
        val (primary, secondary) = resolveDnsPair(enabled, provider)
        val (noteEn, noteAr) = if (enabled) {
            if (appliedNatively) {
                "Adult Content Shield ACTIVE via ${provider.displayNameEn} ($primary / $secondary). Reboot router to refresh already-connected devices." to
                    "حجب محتوى البالغين مفعّل عبر ${provider.displayNameAr} ($primary / $secondary). أعد تشغيل الراوتر لتحديث الأجهزة المتصلة حالياً."
            } else {
                "Shield enabled — set router DHCP DNS to $primary / $secondary if your router blocks remote DNS edits." to
                    "الحماية مفعّلة — اضبط DNS في الراوتر على $primary / $secondary لو موديل راوترك لا يدعم التعديل التلقائي."
            }
        } else {
            "Adult Content Shield OFF — restored standard fast DNS ($primary / $secondary). Reboot router or power-cycle receivers/TVs to clear old DNS." to
                "تم إيقاف حجب محتوى البالغين واستعادة DNS القياسي ($primary / $secondary). أعد تشغيل الراوتر لتحديث الأجهزة المتصلة (مثل الريسيفر) فوراً."
        }

        return AdultContentShieldState(
            isEnabled = enabled,
            provider = provider,
            activePrimaryDns = primary,
            activeSecondaryDns = secondary,
            statusNoteEn = noteEn,
            statusNoteAr = noteAr,
            needsDeviceRefresh = needsDeviceRefresh
        )
    }

    companion object {
        const val STANDARD_PRIMARY_DNS = "1.1.1.1"
        const val STANDARD_SECONDARY_DNS = "1.0.0.1"
    }
}
