package com.zakkerni.app;

public class App extends android.app.Application {
    @Override public void onCreate() { super.onCreate(); L.init(this); PhoneColour.watch(this); }
}
