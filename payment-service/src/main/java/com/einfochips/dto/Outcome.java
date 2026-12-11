package com.einfochips.dto;

import com.einfochips.enums.State;

/** Holds the Wallet result and the reason, if there is one. */
public record Outcome(State state, String reason) {
   
	 static Outcome of(State state) {
         return new Outcome(state, null);
     }
}
