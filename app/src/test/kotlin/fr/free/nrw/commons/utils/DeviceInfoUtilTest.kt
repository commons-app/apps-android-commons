package fr.free.nrw.commons.utils

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkInfo
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.whenever
import fr.free.nrw.commons.utils.DeviceInfoUtil.getConnectionType
import fr.free.nrw.commons.utils.model.ConnectionType
import org.junit.Assert
import org.junit.Test

class DeviceInfoUtilTest {
    @Test
    fun testOffline() {
        Assert.assertEquals(
            ConnectionType.NO_INTERNET,
            getConnectionType(NetworkUtilsTest.getContext(false)),
        )
    }

    @Test
    fun testWifi() {
        Assert.assertEquals(
            ConnectionType.WIFI_NETWORK,
            getConnectionType(contextWith(ConnectivityManager.TYPE_WIFI)),
        )
    }

    @Test
    fun testCellular() {
        Assert.assertEquals(
            ConnectionType.CELLULAR,
            getConnectionType(contextWith(ConnectivityManager.TYPE_MOBILE)),
        )
    }

    @Test
    fun testEthernet() {
        Assert.assertEquals(
            ConnectionType.ETHERNET,
            getConnectionType(contextWith(ConnectivityManager.TYPE_ETHERNET)),
        )
    }

    @Test
    fun testOtherTypeIsUnknown() {
        Assert.assertEquals(
            ConnectionType.UNKNOWN,
            getConnectionType(contextWith(ConnectivityManager.TYPE_BLUETOOTH)),
        )
    }

    companion object {
        private fun contextWith(networkInfoType: Int): Context {
            val networkInfo: NetworkInfo = mock()
            whenever(networkInfo.isConnectedOrConnecting).thenReturn(true)
            whenever(networkInfo.type).thenReturn(networkInfoType)
            val connectivityManager: ConnectivityManager = mock()
            whenever(connectivityManager.activeNetworkInfo).thenReturn(networkInfo)
            val application: Application = mock()
            whenever(application.getSystemService(Context.CONNECTIVITY_SERVICE))
                .thenReturn(connectivityManager)
            val context: Context = mock()
            whenever(context.applicationContext).thenReturn(application)
            return context
        }
    }
}
