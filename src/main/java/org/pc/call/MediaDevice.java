package org.pc.call;

import java.util.Objects;

public class MediaDevice {
    private final String deviceId;
    private final String name;
    private final MediaDeviceType type;
    private final boolean defaultDevice;

    public MediaDevice(String deviceId, String name, MediaDeviceType type, boolean defaultDevice) {
        this.deviceId = requireText(deviceId, "deviceId");
        this.name = requireText(name, "name");
        this.type = Objects.requireNonNull(type, "type");
        this.defaultDevice = defaultDevice;
    }

    public String deviceId() {
        return deviceId;
    }

    public String name() {
        return name;
    }

    public MediaDeviceType type() {
        return type;
    }

    public boolean defaultDevice() {
        return defaultDevice;
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
        return value;
    }
}
