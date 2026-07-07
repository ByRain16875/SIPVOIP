package org.pc.call;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Line;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.Port;

public class MediaDeviceService {
    private List<MediaDevice> microphones = new ArrayList<>();
    private List<MediaDevice> speakers = new ArrayList<>();
    private List<MediaDevice> cameras = new ArrayList<>();
    private MediaDevice selectedMicrophone;
    private MediaDevice selectedSpeaker;
    private MediaDevice selectedCamera;

    public List<MediaDevice> listMicrophones() {
        return Collections.unmodifiableList(microphones);
    }

    public List<MediaDevice> listSpeakers() {
        return Collections.unmodifiableList(speakers);
    }

    public List<MediaDevice> listCameras() {
        return Collections.unmodifiableList(cameras);
    }

    public void selectMicrophone(String deviceId) {
        selectedMicrophone = findDevice(microphones, deviceId, MediaDeviceType.MICROPHONE);
    }

    public void selectSpeaker(String deviceId) {
        selectedSpeaker = findDevice(speakers, deviceId, MediaDeviceType.SPEAKER);
    }

    public void selectCamera(String deviceId) {
        selectedCamera = findDevice(cameras, deviceId, MediaDeviceType.CAMERA);
    }

    public void refreshDevices() {
        microphones = discoverAudioDevices(MediaDeviceType.MICROPHONE);
        speakers = discoverAudioDevices(MediaDeviceType.SPEAKER);
        cameras = discoverCameraDevices();
        selectedMicrophone = selectDefault(microphones, selectedMicrophone);
        selectedSpeaker = selectDefault(speakers, selectedSpeaker);
        selectedCamera = selectDefault(cameras, selectedCamera);
    }

    public MediaDevice selectedMicrophone() {
        return selectedMicrophone;
    }

    public MediaDevice selectedSpeaker() {
        return selectedSpeaker;
    }

    public MediaDevice selectedCamera() {
        return selectedCamera;
    }

    private List<MediaDevice> discoverAudioDevices(MediaDeviceType type) {
        List<MediaDevice> devices = new ArrayList<>();
        Mixer.Info[] mixerInfos = AudioSystem.getMixerInfo();
        for (int index = 0; index < mixerInfos.length; index++) {
            Mixer.Info mixerInfo = mixerInfos[index];
            Mixer mixer = AudioSystem.getMixer(mixerInfo);
            if (supportsAudioType(mixer, type)) {
                devices.add(new MediaDevice(type.name().toLowerCase() + ":" + index, mixerInfo.getName(), type, devices.isEmpty()));
            }
        }
        if (devices.isEmpty()) {
            devices.add(defaultDevice(type));
        }
        return devices;
    }

    private List<MediaDevice> discoverCameraDevices() {
        List<MediaDevice> discoveredCameras = new ArrayList<>();
        discoveredCameras.add(defaultDevice(MediaDeviceType.CAMERA));
        return discoveredCameras;
    }

    private boolean supportsAudioType(Mixer mixer, MediaDeviceType type) {
        if (type == MediaDeviceType.MICROPHONE) {
            return mixer.getTargetLineInfo().length > 0 || supportsPort(mixer, Port.Info.MICROPHONE);
        }
        if (type == MediaDeviceType.SPEAKER) {
            return mixer.getSourceLineInfo().length > 0 || supportsPort(mixer, Port.Info.SPEAKER) || supportsPort(mixer, Port.Info.HEADPHONE);
        }
        return false;
    }

    private boolean supportsPort(Mixer mixer, Port.Info portInfo) {
        try {
            return mixer.isLineSupported(portInfo);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private MediaDevice selectDefault(List<MediaDevice> devices, MediaDevice previousSelection) {
        if (previousSelection != null) {
            for (MediaDevice device : devices) {
                if (device.deviceId().equals(previousSelection.deviceId())) {
                    return device;
                }
            }
        }
        return devices.stream().filter(MediaDevice::defaultDevice).findFirst().orElse(devices.isEmpty() ? null : devices.getFirst());
    }

    private MediaDevice findDevice(List<MediaDevice> devices, String deviceId, MediaDeviceType type) {
        if (deviceId == null || deviceId.isBlank()) {
            throw new IllegalArgumentException("deviceId cannot be blank");
        }
        return devices.stream()
                .filter(device -> device.deviceId().equals(deviceId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown " + type + " device: " + deviceId));
    }

    private MediaDevice defaultDevice(MediaDeviceType type) {
        return new MediaDevice(type.name().toLowerCase() + ":default", "Default " + readableType(type), type, true);
    }

    private String readableType(MediaDeviceType type) {
        return switch (type) {
            case MICROPHONE -> "Microphone";
            case SPEAKER -> "Speaker";
            case CAMERA -> "Camera";
        };
    }
}
