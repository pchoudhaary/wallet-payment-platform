package com.einfochips.dto;

/** Holds the message and its current send attempt. */
public record Message(

		String eventId, String topic, String key, String payload, int attempt

) {

}
