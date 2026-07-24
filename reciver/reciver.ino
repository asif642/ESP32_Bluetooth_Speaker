#include "BluetoothA2DPSink.h"

BluetoothA2DPSink a2dp_sink;

const int playPauseButton = 32;
const int volUpButton = 15;
const int volDownButton = 4;

bool isPlaying = false;
volatile bool buttonPressed = false;
volatile unsigned long lastPressTime = 0;
volatile int pressCount = 0;

unsigned long lastVolUpPress = 0;
unsigned long lastVolDownPress = 0;
const unsigned long debounceDelay = 200;

void IRAM_ATTR playPauseISR() {
    if (millis() - lastPressTime > debounceDelay) {
        buttonPressed = true;
        pressCount++;
        lastPressTime = millis();
    }
}

void IRAM_ATTR volUpISR() {
    if (millis() - lastVolUpPress > debounceDelay) {
        a2dp_sink.set_volume(a2dp_sink.get_volume() + 10);
        lastVolUpPress = millis();
    }
}

void IRAM_ATTR volDownISR() {
    if (millis() - lastVolDownPress > debounceDelay) {
        a2dp_sink.set_volume(a2dp_sink.get_volume() - 10);
        lastVolDownPress = millis();
    }
}

void setup() {
    Serial.begin(115200);
    
    pinMode(playPauseButton, INPUT_PULLUP);
    pinMode(volUpButton, INPUT_PULLUP);
    pinMode(volDownButton, INPUT_PULLUP);
    
    attachInterrupt(digitalPinToInterrupt(playPauseButton), playPauseISR, FALLING);
    attachInterrupt(digitalPinToInterrupt(volUpButton), volUpISR, FALLING);
    attachInterrupt(digitalPinToInterrupt(volDownButton), volDownISR, FALLING);
    
    i2s_pin_config_t pin_config = {
        .mck_io_num = I2S_PIN_NO_CHANGE,
        .bck_io_num = 26,
        .ws_io_num = 25,
        .data_out_num = 27,
        .data_in_num = I2S_PIN_NO_CHANGE
    };
    
    a2dp_sink.set_pin_config(pin_config);
    a2dp_sink.start("ESP32 Speaker");
    a2dp_sink.set_volume(100); // Set initial volume
}

void loop() {
    if (buttonPressed && (millis() - lastPressTime > 1000)) { // 1000ms window for multi-press
        if (pressCount == 1) {
            Serial.println("Play/Pause pressed");
            if (isPlaying) {
                a2dp_sink.pause();
            } else {
                a2dp_sink.play();
            }
            isPlaying = !isPlaying;
        } else if (pressCount == 2) {
            Serial.println("Next Track pressed");
            a2dp_sink.next();
        } else if (pressCount == 3) {
            Serial.println("Previous Track pressed");
            a2dp_sink.previous();
        }
        
        // Reset press count and flag
        pressCount = 0;
        buttonPressed = false;
    }
}