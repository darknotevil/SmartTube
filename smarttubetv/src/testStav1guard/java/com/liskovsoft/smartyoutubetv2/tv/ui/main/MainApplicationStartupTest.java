package com.liskovsoft.smartyoutubetv2.tv.ui.main;

import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = 28, manifest = Config.NONE, application = MainApplication.class)
public class MainApplicationStartupTest {
    @Test public void freshCombinedApplicationStartsAndEnablesIpv6() {
        MainApplication app = (MainApplication) RuntimeEnvironment.getApplication();
        assertEquals(GlobalPreferences.DNS_TYPE_IPV6,
                GlobalPreferences.instance(app).getPreferredDnsType());
        assertEquals(PlayerTweaksData.PLAYER_DATA_SOURCE_OKHTTP,
                PlayerTweaksData.instance(app).getPlayerDataSource());
        assertTrue(app.getSharedPreferences("local_build_defaults", 0)
                .getBoolean("ipv6_initialized", false));
    }

    @Test public void unsupportedSavedDnsModeRevertsToIpv6() {
        MainApplication app = (MainApplication) RuntimeEnvironment.getApplication();
        GlobalPreferences preferences = GlobalPreferences.instance(app);
        preferences.setPreferredDnsType(99);
        PlayerTweaksData.instance(app).setPlayerDataSource(PlayerTweaksData.PLAYER_DATA_SOURCE_CRONET);

        app.initializeCombinedBuildDefaults();

        assertEquals(GlobalPreferences.DNS_TYPE_IPV6, preferences.getPreferredDnsType());
        assertEquals(PlayerTweaksData.PLAYER_DATA_SOURCE_OKHTTP,
                PlayerTweaksData.instance(app).getPlayerDataSource());
    }

    @Test public void savedCustomDnsModeIsPreserved() {
        MainApplication app = (MainApplication) RuntimeEnvironment.getApplication();
        GlobalPreferences preferences = GlobalPreferences.instance(app);
        preferences.setPreferredDnsType(GlobalPreferences.DNS_TYPE_CUSTOM);
        preferences.setCustomDnsServer("1.0.0.1");

        app.initializeCombinedBuildDefaults();

        assertEquals(GlobalPreferences.DNS_TYPE_CUSTOM, preferences.getPreferredDnsType());
        assertEquals("1.0.0.1", preferences.getCustomDnsServer());
    }

    @Test public void supportedSavedDnsModeIsPreserved() {
        MainApplication app = (MainApplication) RuntimeEnvironment.getApplication();
        GlobalPreferences preferences = GlobalPreferences.instance(app);
        preferences.setPreferredDnsType(GlobalPreferences.DNS_TYPE_SYSTEM);

        app.initializeCombinedBuildDefaults();

        assertEquals(GlobalPreferences.DNS_TYPE_SYSTEM, preferences.getPreferredDnsType());
    }
}
