package amberware.events.impl;

import lombok.AllArgsConstructor;
import lombok.Getter;
import amberware.events.api.events.Event;

@Getter
@AllArgsConstructor
public class RotationUpdateEvent implements Event {
    byte type;
}
