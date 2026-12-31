package fr.free.nrw.commons.utils;

import android.app.Application;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Build;

import org.jetbrains.annotations.NotNull;
import org.junit.Before;
import org.junit.Test;

import fr.free.nrw.commons.utils.model.NetworkConnectionType;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class NetworkUtilsTest {

    @Before
    public void setUp() throws Exception {
    }

    @Test
    public void testInternetConnectionEstablished() {
        Context mockContext = getContext(true);
        boolean internetConnectionEstablished = NetworkUtils.isInternetConnectionEstablished(mockContext);
        assertTrue(internetConnectionEstablished);
    }

    @NotNull
    public static Context getContext(boolean connectionEstablished) {
        Context mockContext = mock(Context.class);
        Application mockApplication = mock(Application.class);
        ConnectivityManager mockConnectivityManager = mock(ConnectivityManager.class);
        NetworkInfo mockNetworkInfo = mock(NetworkInfo.class);
        when(mockNetworkInfo.isConnectedOrConnecting())
            .thenReturn(connectionEstablished);
        when(mockConnectivityManager.getActiveNetworkInfo())
            .thenReturn(mockNetworkInfo);
        when(mockApplication.getSystemService(Context.CONNECTIVITY_SERVICE))
            .thenReturn(mockConnectivityManager);
        when(mockContext.getApplicationContext()).thenReturn(mockApplication);
        return mockContext;
    }

    @Test
    public void testInternetConnectionNotEstablished() {
        Context mockContext = getContext(false);
        boolean internetConnectionEstablished = NetworkUtils.isInternetConnectionEstablished(mockContext);
        assertFalse(internetConnectionEstablished);
    }

    @Test
    public void testInternetConnectionStatusForNullContext() {
        boolean internetConnectionEstablished = NetworkUtils.isInternetConnectionEstablished(null);
        assertFalse(internetConnectionEstablished);
    }

    @Test
    public void testInternetConnectionForNullConnectivityManager() {
        Context mockContext = mock(Context.class);
        Application mockApplication = mock(Application.class);
        when(mockApplication.getSystemService(Context.CONNECTIVITY_SERVICE))
                .thenReturn(null);
        when(mockContext.getApplicationContext()).thenReturn(mockApplication);
        boolean internetConnectionEstablished = NetworkUtils.isInternetConnectionEstablished(mockContext);
        assertFalse(internetConnectionEstablished);
    }

    @Test
    public void testWifiNetwork() {
        Context mockContext = mock(Context.class);
        Application mockApplication = mock(Application.class);
        ConnectivityManager mockConnectivityManager = mock(ConnectivityManager.class);
        NetworkInfo mockNetworkInfo = mock(NetworkInfo.class);
        when(mockNetworkInfo.getType())
                .thenReturn(ConnectivityManager.TYPE_WIFI);
        when(mockConnectivityManager.getActiveNetworkInfo())
                .thenReturn(mockNetworkInfo);
        when(mockApplication.getSystemService(Context.CONNECTIVITY_SERVICE))
                .thenReturn(mockConnectivityManager);
        when(mockContext.getApplicationContext()).thenReturn(mockApplication);

        NetworkConnectionType networkType = NetworkUtils.getNetworkType(mockContext);

        assertEquals(networkType, NetworkConnectionType.WIFI);
    }

    private static Context getContextWithTransports(int... transports) {
        Context mockContext = mock(Context.class);
        Application mockApplication = mock(Application.class);
        ConnectivityManager mockConnectivityManager = mock(ConnectivityManager.class);
        Network mockNetwork = mock(Network.class);
        NetworkCapabilities mockCapabilities = mock(NetworkCapabilities.class);
        for (int transport : transports) {
            when(mockCapabilities.hasTransport(transport)).thenReturn(true);
        }
        when(mockConnectivityManager.getActiveNetwork()).thenReturn(mockNetwork);
        when(mockConnectivityManager.getNetworkCapabilities(mockNetwork))
            .thenReturn(mockCapabilities);
        when(mockApplication.getSystemService(Context.CONNECTIVITY_SERVICE))
            .thenReturn(mockConnectivityManager);
        when(mockContext.getApplicationContext()).thenReturn(mockApplication);
        return mockContext;
    }

    private static Context contextWithoutConnectivityManager() {
        Context mockContext = mock(Context.class);
        Application mockApplication = mock(Application.class);
        when(mockApplication.getSystemService(Context.CONNECTIVITY_SERVICE)).thenReturn(null);
        when(mockContext.getApplicationContext()).thenReturn(mockApplication);
        return mockContext;
    }

    private static Context getLegacyContext(int networkInfoType) {
        Context mockContext = mock(Context.class);
        Application mockApplication = mock(Application.class);
        ConnectivityManager mockConnectivityManager = mock(ConnectivityManager.class);
        NetworkInfo mockNetworkInfo = mock(NetworkInfo.class);
        when(mockNetworkInfo.getType()).thenReturn(networkInfoType);
        when(mockConnectivityManager.getActiveNetworkInfo()).thenReturn(mockNetworkInfo);
        when(mockApplication.getSystemService(Context.CONNECTIVITY_SERVICE))
            .thenReturn(mockConnectivityManager);
        when(mockContext.getApplicationContext()).thenReturn(mockApplication);
        return mockContext;
    }

    @Test
    public void testCapabilitiesWifi() {
        Context context = getContextWithTransports(NetworkCapabilities.TRANSPORT_WIFI);
        assertEquals(NetworkConnectionType.WIFI,
            NetworkUtils.getNetworkType(context, Build.VERSION_CODES.M));
    }

    @Test
    public void testCapabilitiesCellular() {
        Context context = getContextWithTransports(NetworkCapabilities.TRANSPORT_CELLULAR);
        assertEquals(NetworkConnectionType.CELLULAR,
            NetworkUtils.getNetworkType(context, Build.VERSION_CODES.R));
    }

    @Test
    public void testCapabilitiesEthernet() {
        Context context = getContextWithTransports(NetworkCapabilities.TRANSPORT_ETHERNET);
        assertEquals(NetworkConnectionType.ETHERNET,
            NetworkUtils.getNetworkType(context, Build.VERSION_CODES.R));
    }

    @Test
    public void testCapabilitiesWifiWinsOverCellular() {
        Context context = getContextWithTransports(
            NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.TRANSPORT_CELLULAR);
        assertEquals(NetworkConnectionType.WIFI,
            NetworkUtils.getNetworkType(context, Build.VERSION_CODES.R));
    }

    @Test
    public void testCapabilitiesWithOtherTransportIsUnknown() {
        Context context = getContextWithTransports(NetworkCapabilities.TRANSPORT_VPN);
        assertEquals(NetworkConnectionType.UNKNOWN,
            NetworkUtils.getNetworkType(context, Build.VERSION_CODES.R));
    }
    @Test
    public void testNoActiveNetworkIsUnknown() {
        Context mockContext = mock(Context.class);
        Application mockApplication = mock(Application.class);
        ConnectivityManager mockManager = mock(ConnectivityManager.class);
        when(mockApplication.getSystemService(Context.CONNECTIVITY_SERVICE)).thenReturn(mockManager);
        when(mockContext.getApplicationContext()).thenReturn(mockApplication);

        assertEquals(NetworkConnectionType.UNKNOWN,
            NetworkUtils.getNetworkType(mockContext, Build.VERSION_CODES.R));
    }

    @Test
    public void testNullConnectivityManagerIsUnknown() {
        assertEquals(NetworkConnectionType.UNKNOWN,
            NetworkUtils.getNetworkType(contextWithoutConnectivityManager(), Build.VERSION_CODES.R));
    }

    @Test
    public void testNullConnectivityManagerIsUnknownOnLegacyApi() {
        assertEquals(NetworkConnectionType.UNKNOWN,
            NetworkUtils.getNetworkType(
                contextWithoutConnectivityManager(), Build.VERSION_CODES.LOLLIPOP_MR1));
    }

    @Test
    public void testNullCapabilitiesIsUnknown() {
        Context mockContext = mock(Context.class);
        Application mockApplication = mock(Application.class);
        ConnectivityManager mockManager = mock(ConnectivityManager.class);
        Network mockNetwork = mock(Network.class);
        when(mockManager.getActiveNetwork()).thenReturn(mockNetwork);
        when(mockApplication.getSystemService(Context.CONNECTIVITY_SERVICE)).thenReturn(mockManager);
        when(mockContext.getApplicationContext()).thenReturn(mockApplication);

        assertEquals(NetworkConnectionType.UNKNOWN,
            NetworkUtils.getNetworkType(mockContext, Build.VERSION_CODES.R));
    }
    @Test
    public void testLegacyMobileIsCellular() {
        Context context = getLegacyContext(ConnectivityManager.TYPE_MOBILE);
        assertEquals(NetworkConnectionType.CELLULAR,
            NetworkUtils.getNetworkType(context, Build.VERSION_CODES.LOLLIPOP_MR1));
    }

    @Test
    public void testLegacyEthernet() {
        Context context = getLegacyContext(ConnectivityManager.TYPE_ETHERNET);
        assertEquals(NetworkConnectionType.ETHERNET,
            NetworkUtils.getNetworkType(context, Build.VERSION_CODES.LOLLIPOP_MR1));
    }
}
