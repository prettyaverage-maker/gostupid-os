package com.gostupid.launcher

/** Every full screen in GoStupid. Home is the base; the rest open on top of it. */
enum class Screen(val title: String) {
    Home("Home"),
    Settings("Settings"),
    Calculator("Calculator"),
    Display("Display"),
    Maps("Maps"),
    Wifi("Wi-Fi"),
    Bluetooth("Bluetooth"),
    Mobile("Mobile network"),
    Markets("Markets"),
    Phone("Phone"),
    Contacts("Contacts"),
    Messages("Messages"),
    Camera("Camera"),
    Clock("Clock"),
    Music("Music"),
    Notifications("Notifications"),
}
