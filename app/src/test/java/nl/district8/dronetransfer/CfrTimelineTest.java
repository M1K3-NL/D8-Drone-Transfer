package nl.district8.dronetransfer;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class CfrTimelineTest {
    @Test public void convertsDroneFrameRatesWithoutSpeedChange() {
        for (double rate : new double[]{25, 30_000.0 / 1001, 30, 48, 50, 60_000.0 / 1001, 60, 100, 120}) {
            for (int count : new int[]{3, 30, 394, 600, 1501}) {
                long duration = Math.round(count * 1_000_000.0 / rate);
                if (CfrTimeline.frameCount(duration) < 1) continue;
                CfrTimeline timeline = new CfrTimeline(duration);
                long frames = 0;
                long start = 100_000;
                for (int i = 0; i < count; i++) {
                    long input = start + Math.round(i * 1_000_000.0 / rate);
                    long selected = timeline.select(input);
                    if (selected == CfrTimeline.DROP) continue;
                    assertEquals(start + frames * CfrTimeline.INTERVAL_US, selected);
                    assertTrue(Math.abs(selected - input) <= CfrTimeline.INTERVAL_US / 2);
                    frames++;
                }
                assertEquals(CfrTimeline.frameCount(duration), frames);
                assertTrue(Math.abs(frames * CfrTimeline.INTERVAL_US - duration) <= CfrTimeline.INTERVAL_US / 2 + 1);
            }
        }
    }

    @Test public void keepsEveryOtherFrameAt50Fps() {
        CfrTimeline timeline = new CfrTimeline(200_000);
        for (int i = 0; i < 10; i++) {
            assertEquals(i % 2 == 0 ? i * 20_000L : CfrTimeline.DROP, timeline.select(i * 20_000L));
        }
    }

    @Test(expected = IllegalStateException.class) public void rejectsMissingFrameSlot() {
        CfrTimeline timeline = new CfrTimeline(200_000);
        timeline.select(0);
        timeline.select(100_000);
    }
}
