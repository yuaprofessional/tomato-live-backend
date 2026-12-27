package com.tomato.live.locations;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LocationServiceTest {
    @Test void distanceBetweenOneDegreeOfLatitudeIsAbout111Kilometers() {
        assertEquals(111.2, LocationService.haversine(0,0,1,0), 0.3);
    }
    @Test void identicalCoordinatesHaveZeroDistance() {
        assertEquals(0, LocationService.haversine(12.9,77.5,12.9,77.5), 0.0001);
    }
}
