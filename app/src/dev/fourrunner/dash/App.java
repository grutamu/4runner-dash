package dev.fourrunner.dash;

import android.app.Application;

/** Owns the links to the radio, so data keeps being collected while CarPlay is on screen. */
public class App extends Application {
    TwLink tw;
    CarInfo car;
    Recorder log;

    @Override public void onCreate() {
        super.onCreate();
        log = new Recorder(this);
        tw = new TwLink(log);
        car = new CarInfo(this, log);
        tw.open();
        car.bind();
    }
}
