package com.lollipop.auditory.player

sealed class AudioFlag(val value: String) {

    class Excellent(value: String) : AudioFlag(value)

    class Good(value: String) : AudioFlag(value)

    class Ordinary(value: String) : AudioFlag(value)

}
