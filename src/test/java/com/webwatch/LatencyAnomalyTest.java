package com.webwatch;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class LatencyAnomalyTest {
 @Test void flagsLargeSpikesOnlyWithEnoughHistory(){
   assertFalse(LatencyAnomaly.isAnomaly(9,100,10,1000));
   assertFalse(LatencyAnomaly.isAnomaly(30,100,10,200));
   assertTrue(LatencyAnomaly.isAnomaly(30,100,10,400));
   assertFalse(LatencyAnomaly.isAnomaly(30,100,200,500));
 }
}
