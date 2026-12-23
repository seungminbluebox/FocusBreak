package com.focusbreak.poc;

import static com.focusbreak.poc.MascotPose.REST;
import static com.focusbreak.poc.MascotPose.Reaction.LEFT;
import static com.focusbreak.poc.MascotPose.Reaction.RIGHT;
import static com.focusbreak.poc.MascotPose.Reaction.WINK;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MascotPoseTest {
    @Test
    public void greetingOnlyBlinksBothEyes() {
        assertEquals(REST, MascotPose.blink(0));
        MascotPose closed = MascotPose.blink(90);
        assertEquals(.14f, closed.leftEye(), .001f);
        assertEquals(closed.leftEye(), closed.rightEye(), 0);
        assertEquals(0, closed.x(), 0);
        assertEquals(0, closed.y(), 0);
        assertEquals(1, closed.scale(), 0);
        assertEquals(0, closed.dotY(), 0);
        assertEquals(REST, MascotPose.blink(MascotPose.BLINK_MS));
    }

    @Test
    public void idleGlanceBlinksOnceWithoutMovingBadgeOrDot() {
        for (boolean right : new boolean[] {true, false}) {
            assertEquals(REST, MascotPose.idleGlance(right, 0));
            int blinks = 0;
            boolean closed = false;
            for (int ms = 0; ms <= MascotPose.IDLE_GLANCE_MS; ms++) {
                MascotPose pose = MascotPose.idleGlance(right, ms);
                float distance = right ? pose.x() : -pose.x();
                assertTrue(distance >= 0 && distance <= 2.8f);
                assertEquals(0, pose.y(), 0);
                assertEquals(1, pose.scale(), 0);
                assertEquals(0, pose.dotY(), 0);
                assertEquals(pose.leftEye(), pose.rightEye(), 0);
                if (pose.leftEye() < .2f && !closed) {
                    assertEquals(2.8f, distance, .001f);
                    blinks++;
                }
                closed = pose.leftEye() < .2f;
            }
            assertEquals(1, blinks);
            assertEquals(REST, MascotPose.idleGlance(right, MascotPose.IDLE_GLANCE_MS));
        }
    }

    @Test
    public void rightGlanceBlinksOnceAndBouncesDot() {
        MascotPose glance = REST.interact(RIGHT, 350);
        assertTrue(glance.x() > 0);
        assertEquals(.14f, glance.leftEye(), .001f);
        assertEquals(glance.leftEye(), glance.rightEye(), 0);
        assertTrue(REST.interact(RIGHT, 650).dotY() < 0);
        assertTrue(REST.interact(RIGHT, 80).scale() < 1);
        assertTrue(REST.interact(RIGHT, 245).scale() > 1);
    }

    @Test
    public void leftGlanceBlinksTwiceBeforeWinkAtDot() {
        assertEquals(LEFT, RIGHT.next());
        assertEquals(WINK, LEFT.next());
        assertEquals(RIGHT, WINK.next());
        for (int ms : new int[] {295, 450}) {
            MascotPose glance = REST.interact(LEFT, ms);
            assertTrue(glance.x() < 0);
            assertEquals(.14f, glance.leftEye(), .001f);
            assertEquals(glance.leftEye(), glance.rightEye(), 0);
        }
        assertEquals(1, REST.interact(LEFT, 375).leftEye(), 0);
        MascotPose wink = REST.interact(WINK, 380);
        assertTrue(wink.x() > 0 && wink.y() < 0);
        assertEquals(1, wink.leftEye(), 0);
        assertEquals(.14f, wink.rightEye(), .001f);
    }

    @Test
    public void interruptedTapsContinueFromCurrentPoseAndReturnToRest() {
        MascotPose pose = MascotPose.blink(90);
        for (MascotPose.Reaction reaction : MascotPose.Reaction.values()) {
            assertEquals(pose, pose.interact(reaction, 0));
            assertEquals(REST, pose.interact(reaction, MascotPose.TAP_MS));
            pose = pose.interact(reaction, 350);
        }
    }
}
