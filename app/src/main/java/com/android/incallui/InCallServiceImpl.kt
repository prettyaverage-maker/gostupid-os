package com.android.incallui

/**
 * Telecom binds the system dialer's in-call UI at the fixed class name
 * `com.android.incallui.InCallServiceImpl` (its own built-in default). GoStupid is the system
 * dialer, so this is the name it looks for; all the behaviour lives in [GoInCallService].
 */
class InCallServiceImpl : com.gostupid.launcher.phone.GoInCallService()
