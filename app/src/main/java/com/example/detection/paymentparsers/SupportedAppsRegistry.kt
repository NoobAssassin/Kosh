package com.example.detection.paymentparsers

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

data class SupportedAppConfig(
    val id: String,
    val displayName: String,
    val packageName: String,
    val isUpiApp: Boolean
)

object SupportedAppsRegistry {
    const val PKG_GOOGLE_PAY = "com.google.android.apps.nbu.paisa.user"
    const val PKG_PHONEPE = "com.phonepe.app"
    const val PKG_PAYTM = "net.one97.paytm"
    const val PKG_BHIM = "in.org.npci.upiapp"
    const val PKG_WHATSAPP = "com.whatsapp"
    const val PKG_WHATSAPP_BUSINESS = "com.whatsapp.w4b"

    // Indian FinTech & Credit Card / UPI Apps
    const val PKG_CRED = "com.dreamplug.androidapp"
    const val PKG_AMAZON_PAY = "in.amazon.mShop.android.shopping"
    const val PKG_SLICE = "indwin.c3.shareapp"
    const val PKG_JUPITER = "money.jupiter"
    const val PKG_FI_MONEY = "com.epi.fi"
    const val PKG_NAVI = "com.naviapp"
    const val PKG_SUPER_MONEY = "money.super.payments"

    const val PKG_GOOGLE_MESSAGES = "com.google.android.apps.messaging"
    const val PKG_AOSP_MMS = "com.android.mms"
    const val PKG_ONEPLUS_MMS = "com.oneplus.mms"
    const val PKG_SAMSUNG_MESSAGES = "com.samsung.android.messaging"

    val supportedUpiApps: List<SupportedAppConfig> = listOf(
        SupportedAppConfig("gpay", "Google Pay", PKG_GOOGLE_PAY, true),
        SupportedAppConfig("phonepe", "PhonePe", PKG_PHONEPE, true),
        SupportedAppConfig("paytm", "Paytm", PKG_PAYTM, true),
        SupportedAppConfig("bhim", "BHIM", PKG_BHIM, true),
        SupportedAppConfig("cred", "CRED", PKG_CRED, true),
        SupportedAppConfig("amazon_pay", "Amazon Pay", PKG_AMAZON_PAY, true),
        SupportedAppConfig("slice", "Slice", PKG_SLICE, true),
        SupportedAppConfig("jupiter", "Jupiter", PKG_JUPITER, true),
        SupportedAppConfig("fi_money", "Fi Money", PKG_FI_MONEY, true),
        SupportedAppConfig("navi", "Navi UPI", PKG_NAVI, true),
        SupportedAppConfig("super_money", "Super.money", PKG_SUPER_MONEY, true),
        SupportedAppConfig("whatsapp", "WhatsApp Payments", PKG_WHATSAPP, true),
        SupportedAppConfig("whatsapp_business", "WhatsApp Business", PKG_WHATSAPP_BUSINESS, true)
    )

    val supportedSmsApps: List<SupportedAppConfig> = listOf(
        SupportedAppConfig("google_messages", "Google Messages", PKG_GOOGLE_MESSAGES, false),
        SupportedAppConfig("oneplus_messages", "OxygenOS / ColorOS Messages", PKG_AOSP_MMS, false),
        SupportedAppConfig("oneplus_legacy", "OnePlus Messages", PKG_ONEPLUS_MMS, false),
        SupportedAppConfig("samsung_messages", "Samsung Messages", PKG_SAMSUNG_MESSAGES, false)
    )

    fun defaultUpiPackageNames(): Set<String> = supportedUpiApps.map { it.packageName }.toSet()
    fun defaultSmsPackageNames(): Set<String> = supportedSmsApps.map { it.packageName }.toSet()

    fun displayNameForPackage(packageName: String): String {
        return (supportedUpiApps + supportedSmsApps)
            .firstOrNull { it.packageName == packageName }
            ?.displayName
            ?: packageName
    }

    fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}
