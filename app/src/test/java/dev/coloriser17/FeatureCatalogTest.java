package dev.coloriser17;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class FeatureCatalogTest {
    @Test
    public void catalogMatchesFeatureKeys() {
        Set<String> keys = new HashSet<>();
        for (FeatureCatalog.Section section : FeatureCatalog.sections()) {
            assertTrue("Section must have a header", section.headerRes != 0);
            assertTrue("Section must have features", section.features.length > 0);
            for (FeatureCatalog.Feature feature : section.features) {
                assertNotNull(feature.icon);
                assertTrue("Title resource missing", feature.titleRes != 0);
                assertTrue("Subtitle resource missing", feature.subtitleRes != 0);
                assertTrue("Duplicate catalog key: " + feature.key, keys.add(feature.key));
            }
        }
        Set<String> expected = new HashSet<>();
        for (String key : SettingsKeys.FEATURES) expected.add(key);
        assertEquals("Every SettingsKeys feature needs one settings row", expected, keys);
    }
}
