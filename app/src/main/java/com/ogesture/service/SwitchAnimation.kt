package com.ogesture.service

import android.app.ActivityOptions
import android.content.Context
import android.os.Bundle
import com.ogesture.R

/**
 * Slides the apps the way the finger went: older apps sit to the left. The system decides
 * whether to use it; some phones insist on their own animation.
 */
fun switchAnimation(context: Context, older: Boolean): Bundle = if (older) {
    ActivityOptions.makeCustomAnimation(context, R.anim.switch_in_from_left, R.anim.switch_out_to_right)
} else {
    ActivityOptions.makeCustomAnimation(context, R.anim.switch_in_from_right, R.anim.switch_out_to_left)
}.toBundle()
