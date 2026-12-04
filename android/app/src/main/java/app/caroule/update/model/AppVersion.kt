package app.caroule.update.model

/**
 * A version of the app published by the server with its APK (US19): [versionCode] always increases from one
 * deployment to the next; [versionName] is shown to people; [apkUrl] is the full address of the APK.
 */
data class AppVersion(val versionCode: Int, val versionName: String, val apkUrl: String)
