package com.galaxybuds.client.device

import com.galaxybuds.client.core.Models
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceSpecFeatureTest {
    @Test
    fun temperatureCapabilityIsModelBased() {
        assertFalse(DeviceSpecHelper.findByModel(Models.BudsCore)!!.supports(Features.Temperature))
        assertFalse(DeviceSpecHelper.findByModel(Models.NULL)!!.supports(Features.Temperature))
        assertTrue(DeviceSpecHelper.findByModel(Models.Buds)!!.supports(Features.Temperature))
        assertTrue(DeviceSpecHelper.findByModel(Models.Buds2)!!.supports(Features.Temperature))
        assertTrue(DeviceSpecHelper.findByModel(Models.Buds4Pro)!!.supports(Features.Temperature))
    }
}
