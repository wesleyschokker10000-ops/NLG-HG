package nl.kingdomserver.hungergames.listener;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CommandWhitelistListenerTest {

    @Test
    void extractsTheBareCommandLabel() {
        assertEquals("spawn", CommandWhitelistListener.label("/spawn"));
        assertEquals("tp", CommandWhitelistListener.label("/Minecraft:TP Henk"));
        assertEquals("toernooi", CommandWhitelistListener.label("/toernooi leave"));
        assertEquals("msg", CommandWhitelistListener.label("/essentials:msg Piet hoi"));
    }
}
