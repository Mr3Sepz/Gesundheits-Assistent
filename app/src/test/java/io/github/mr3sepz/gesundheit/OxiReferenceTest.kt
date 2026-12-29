package io.github.mr3sepz.gesundheit

import io.github.mr3sepz.gesundheit.core.*
import org.junit.Assert.*
import org.junit.Test

class OxiReferenceTest {
    @Test fun boundaries() {
        assertEquals(listOf(0,0,1,1,2,2,3),listOf(0.0,21.69,21.7,34.49,34.5,53.79,53.8).map(OxiReference::band))
    }
    @Test fun onlyFullNights() {
        for(f in WearO2.Filter.entries) {
            assertEquals(f==WearO2.Filter.COUNTED,OxiReference.compare(true,false,f))
            assertFalse(OxiReference.compare(true,true,f))
            assertFalse(OxiReference.compare(false,false,f))
        }
        assertEquals(3,OxiReference.sources.size)
    }
}
