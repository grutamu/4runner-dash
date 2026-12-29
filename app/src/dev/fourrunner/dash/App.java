package dev.fourrunner.dash;

import android.app.Application;

/** Owns the links to the radio, so data keeps being collected while CarPlay is on screen. */
public class App extends Application {
    TwLink tw;
    CarInfo car;
    Recorder log;
    Engine engine;
    Volume volume;

    @Override public void onCreate() {
        super.onCreate();
        log = new Recorder(this);
        tw = new TwLink(log);
        car = new CarInfo(this, log);
        engine = new Engine(this, car);
        tw.listeners.add(engine::frame);
        volume = new Volume(this, r -> engine.setReverse(r));
        tw.open();
        car.bind();
    }
}
