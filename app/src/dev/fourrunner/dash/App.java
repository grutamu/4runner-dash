package dev.fourrunner.dash;

import android.app.Application;

/** Owns the links to the radio, so data keeps being collected while CarPlay is on screen. */
public class App extends Application {
    TwLink tw;
    CarInfo car;
    Recorder log;
    Engine engine;
    Volume volume;
    Screen screen;
    NowPlaying playing;

    @Override public void onCreate() {
        super.onCreate();
        log = new Recorder(this);
        tw = new TwLink(log);
        car = new CarInfo(this, log);
        screen = new Screen(this);
        engine = new Engine(this, car);
        tw.listeners.add(engine::frame);
        volume = new Volume(this, log, r -> engine.setReverse(r));
        playing = new NowPlaying(this);
        tw.open();
        car.bind();
    }
}
