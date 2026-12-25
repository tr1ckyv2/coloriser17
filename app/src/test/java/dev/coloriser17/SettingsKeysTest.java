package dev.coloriser17;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class SettingsKeysTest {
    @Test
    public void featureKeysAreUniqueAndNamespaced() {
        Set<String> unique = new HashSet<>();
        for (String key : SettingsKeys.FEATURES) {
            boolean coloriserKey = FeatureCatalog.isIosKey(key);
            assertTrue("Feature key must be namespaced or an Coloriser 17 key: " + key,
                    key.startsWith("ios_") || coloriserKey);
            assertTrue("Duplicate feature key: " + key, unique.add(key));
            assertNotEquals(SettingsKeys.MASTER, key);
        }
        assertEquals(SettingsKeys.FEATURES.length, unique.size());
    }

    @Test
    public void onlyExperimentalFeaturesStartDisabled() {
        java.util.Set<String> disabled = new java.util.HashSet<>(java.util.Arrays.asList(
                SettingsKeys.IOS_APPLE_RAT, SettingsKeys.IOS_APPLE_BATTERY,
                SettingsKeys.IOS_RAT_WEIGHT_CUSTOM, SettingsKeys.IOS_BAT_WEIGHT_CUSTOM,
                SettingsKeys.IOS_INSIDE, SettingsKeys.IOS_CAPSULES, SettingsKeys.IOS_FOCUS,
                SettingsKeys.IOS_HIDE_APPS, SettingsKeys.IOS_NOTIFICATION_SIZE,
                SettingsKeys.IOS_IMMERSIVE_NAV));
        for (String key : SettingsKeys.FEATURES) {
            boolean expected = !disabled.contains(key);
            assertEquals("Unexpected default for " + key, expected, SettingsKeys.defaultValue(key));
        }
        assertFalse(SettingsKeys.defaultValue(SettingsKeys.IOS_INSIDE));
        assertFalse(SettingsKeys.defaultValue(SettingsKeys.IOS_IMMERSIVE_NAV));
        assertFalse(SettingsKeys.defaultValue(SettingsKeys.IOS_APPLE_BATTERY));
        assertTrue(SettingsKeys.defaultValue(SettingsKeys.IOS_STYLE));
        assertTrue(SettingsKeys.defaultValue(SettingsKeys.IOS_AUTO_LOCATION));
        assertTrue(SettingsKeys.defaultValue(SettingsKeys.IOS_GLYPHS));
        assertTrue(SettingsKeys.defaultValue(SettingsKeys.HOME_INDICATOR));
    }
}
