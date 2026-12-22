package app.hopps.chatbot.hoppler.assistant;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkerParserTest {

    private static String run(MarkerParser parser, String... chunks) {
        StringBuilder out = new StringBuilder();
        for (String chunk : chunks) {
            out.append(parser.accept(chunk));
        }
        return out.append(parser.finish()).toString();
    }

    @Test
    void textWithoutMarkerIsPassedOnUnchanged() {
        MarkerParser parser = new MarkerParser();

        assertEquals("Das geht so: erst Belege, dann Hochladen.",
                run(parser, "Das geht so: ", "erst Belege, ", "dann Hochladen."));
        assertFalse(parser.unknown());
    }

    @Test
    void markerAtTheEndIsRemovedWithTheSpaceBeforeIt() {
        MarkerParser parser = new MarkerParser();

        assertEquals("Dazu habe ich keine Information.", run(parser, "Dazu habe ich keine Information. [[unknown]]"));
        assertTrue(parser.unknown());
    }

    @Test
    void markerSplitOverChunksIsRemoved() {
        MarkerParser parser = new MarkerParser();

        assertEquals("Weiß ich nicht.", run(parser, "Weiß ich nicht. [", "[unk", "nown", "]]"));
        assertTrue(parser.unknown());
    }

    @Test
    void markerIsFoundCaseInsensitive() {
        MarkerParser parser = new MarkerParser();

        assertEquals("Unklar.", run(parser, "Unklar.\n[[UNKNOWN]]"));
        assertTrue(parser.unknown());
    }

    @Test
    void anAlmostMarkerIsSentWhenTheAnswerEnds() {
        MarkerParser parser = new MarkerParser();

        assertEquals("Eine Liste [[1]] und [[unk", run(parser, "Eine Liste [[1]] und ", "[[unk"));
        assertFalse(parser.unknown());
    }

    @Test
    void heldBackTextIsSentWithTheNextChunk() {
        MarkerParser parser = new MarkerParser();

        assertEquals("a", parser.accept("a [["));
        assertEquals(" [[[x]b", parser.accept("[x]b"));
    }
}
