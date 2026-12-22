package com.perflyst.twire.chat

import com.github.philippheuer.events4j.core.EventManager
import com.github.philippheuer.events4j.simple.SimpleEventHandler
import com.github.philippheuer.events4j.simple.domain.EventSubscriber
import com.github.twitch4j.chat.events.IRCEventHandler
import com.github.twitch4j.chat.events.channel.IRCMessageEvent
import com.github.twitch4j.chat.util.MessageParser
import org.junit.Assert.assertEquals
import org.junit.Test

/** Sends lines through the same event system as the chat connection does */
class ChatDeliveryTest {
    private val received = ArrayList<String>()

    @EventSubscriber
    private fun onEvent(event: IRCMessageEvent) {
        val line = IrcMessageReader.read(event) ?: return
        received.add(listOf(line.systemMessage, line.text).filter { it.isNotEmpty() }.joinToString(" | "))
    }

    private fun deliver(vararg lines: String) {
        val manager = EventManager()
        manager.autoDiscovery()
        manager.setDefaultEventHandler(SimpleEventHandler::class.java)
        IRCEventHandler(manager)
        manager.getEventHandler(SimpleEventHandler::class.java).registerListener(this)
        for (line in lines) manager.publish(MessageParser.parse(line, emptyMap(), emptyMap(), emptyList())!!)
    }

    @Test
    fun `a subscription and the message after it arrive`() {
        deliver(
            "@badge-info=subscriber/5;badges=subscriber/3,premium/1;color=#1E90FF;display-name=Subber;emotes=;flags=;id=77;login=subber;mod=0;msg-id=resub;msg-param-cumulative-months=5;msg-param-months=0;msg-param-multimonth-duration=0;msg-param-multimonth-tenure=0;msg-param-should-share-streak=0;msg-param-sub-plan-name=Channel\\sSub;msg-param-sub-plan=Prime;msg-param-was-gifted=false;room-id=1;subscriber=1;system-msg=Subber\\ssubscribed\\swith\\sPrime.\\sThey've\\ssubscribed\\sfor\\s5\\smonths!;tmi-sent-ts=1700000000000;user-id=3;user-type= :tmi.twitch.tv USERNOTICE #channel :love it",
            "@color=;display-name=lastone;emotes=;id=78;room-id=1;user-id=4;tmi-sent-ts=1700000000001 :lastone!lastone@lastone.tmi.twitch.tv PRIVMSG #channel :end"
        )
        assertEquals(listOf("Subber subscribed with Prime. They've subscribed for 5 months! | love it", "end"), received)
    }
}
