package com.proctor.eval;

import com.proctor.rules.EventType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LabelFileTest {

    @Test
    void parsesEventsAndConvertsSecondsToMilliseconds() {
        List<GroundTruthEvent> events = LabelFile.parse("LOOKING_AWAY,12.0,18.5\nNO_FACE,40,47\n");

        assertEquals(2, events.size());
        assertEquals(new GroundTruthEvent(EventType.LOOKING_AWAY, 12_000, 18_500), events.get(0));
        assertEquals(new GroundTruthEvent(EventType.NO_FACE, 40_000, 47_000), events.get(1));
    }

    @Test
    void ignoresCommentsAndBlankLinesAndIsLenientAboutTheTypeName() {
        List<GroundTruthEvent> events = LabelFile.parse("# type,start,end\n\n  looking away , 10 , 15  \nmultiple-faces,20,25\n");

        assertEquals(2, events.size());
        assertEquals(EventType.LOOKING_AWAY, events.get(0).type());
        assertEquals(EventType.MULTIPLE_FACES, events.get(1).type());
    }

    @Test
    void anEmptyFileGivesNoEvents() {
        assertTrue(LabelFile.parse("").isEmpty());
    }

    @Test
    void badLinesNameTheirLineNumber() {
        IllegalArgumentException wrongCount = assertThrows(IllegalArgumentException.class,
                () -> LabelFile.parse("NO_FACE,1,2\nNO_FACE,5\n"));
        IllegalArgumentException wrongType = assertThrows(IllegalArgumentException.class,
                () -> LabelFile.parse("PHONE,1,2\n"));
        IllegalArgumentException backwards = assertThrows(IllegalArgumentException.class,
                () -> LabelFile.parse("NO_FACE,9,3\n"));

        assertTrue(wrongCount.getMessage().startsWith("line 2"));
        assertTrue(wrongType.getMessage().startsWith("line 1"));
        assertTrue(backwards.getMessage().startsWith("line 1"));
    }
}
