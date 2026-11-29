package com.galaxybuds.client.protocol.encoders

import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.device.DeviceSpec
import com.galaxybuds.client.device.DeviceSpecHelper
import com.galaxybuds.client.device.StubDeviceSpec

/** Ported from BaseMessageEncoder.cs. */
abstract class BaseMessageEncoder {
    var targetModel: Models = Models.NULL

    protected val spec: DeviceSpec
        get() = DeviceSpecHelper.findByModel(targetModel) ?: StubDeviceSpec

    abstract fun encode(): SppMessage
}