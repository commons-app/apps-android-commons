package fr.free.nrw.commons.utils

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import android.os.Build
import androidx.annotation.VisibleForTesting
import fr.free.nrw.commons.utils.model.NetworkConnectionType

object NetworkUtils {
    /**
     * https://developer.android.com/training/monitoring-device-state/connectivity-monitoring#java
     * Check if internet connection is established.
     *
     * @param context context passed to this method could be null.
     * @return Returns current internet connection status. Returns false if null context was passed.
     */
    @SuppressLint("MissingPermission")
    @JvmStatic
    fun isInternetConnectionEstablished(context: Context?): Boolean {
        if (context == null) {
            return false
        }

        val activeNetwork = getNetworkInfo(context)
        return activeNetwork != null && activeNetwork.isConnectedOrConnecting
    }

    /**
     * Detect network connection type.
     * The cellular generation (2G/3G/4G) is not reported, because reading it
     * requires a phone-state permission.
     */
    @JvmStatic
    fun getNetworkType(context: Context): NetworkConnectionType = getNetworkType(context, Build.VERSION.SDK_INT)

    /**
     * Same as above, with the API level passed in so that both code paths can be tested.
     */
    @VisibleForTesting
    @JvmStatic
    fun getNetworkType(
        context: Context,
        sdkInt: Int,
    ): NetworkConnectionType =
        if (sdkInt >= Build.VERSION_CODES.M) {
            networkTypeFromCapabilities(context)
        } else {
            networkTypeFromNetworkInfo(context)
        }

    @TargetApi(Build.VERSION_CODES.M)
    @SuppressLint("MissingPermission")
    private fun networkTypeFromCapabilities(context: Context): NetworkConnectionType {
        val capabilities =
            getConnectivityManager(context)?.let { manager ->
                manager.activeNetwork?.let { manager.getNetworkCapabilities(it) }
            } ?: return NetworkConnectionType.UNKNOWN

        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ->
                NetworkConnectionType.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ->
                NetworkConnectionType.CELLULAR
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ->
                NetworkConnectionType.ETHERNET
            else -> NetworkConnectionType.UNKNOWN
        }
    }

    // Only used below API 23, where NetworkCapabilities cannot be queried for the active network.
    @Suppress("DEPRECATION")
    private fun networkTypeFromNetworkInfo(context: Context): NetworkConnectionType =
        when (getNetworkInfo(context)?.type) {
            ConnectivityManager.TYPE_WIFI -> NetworkConnectionType.WIFI
            ConnectivityManager.TYPE_MOBILE -> NetworkConnectionType.CELLULAR
            ConnectivityManager.TYPE_ETHERNET -> NetworkConnectionType.ETHERNET
            else -> NetworkConnectionType.UNKNOWN
        }

    private fun getConnectivityManager(context: Context): ConnectivityManager? =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? ConnectivityManager

    /**
     * Extracted private method to get nullable network info
     */
    @JvmStatic
    private fun getNetworkInfo(context: Context): NetworkInfo? {
        val connectivityManager =
            context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return null

        return connectivityManager.activeNetworkInfo
    }
}
