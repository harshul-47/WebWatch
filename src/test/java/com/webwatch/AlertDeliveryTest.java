package com.webwatch;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class AlertDeliveryTest {
 @Test void onlyOfficialDiscordWebhookUrls(){
  assertTrue(AlertDelivery.validWebhook("https://discord.com/api/webhooks/123456789012345678/abcdefghijklmnopqrstuvwxyz12345"));
  assertFalse(AlertDelivery.validWebhook("https://discord.com.example.org/api/webhooks/123456789012345678/abcdefghijklmnopqrstuvwxyz12345"));
  assertFalse(AlertDelivery.validWebhook("http://discord.com/api/webhooks/123456789012345678/abcdefghijklmnopqrstuvwxyz12345"));
  assertFalse(AlertDelivery.validWebhook("https://discord.com/api/webhooks/123456789012345678/abcdefghijklmnopqrstuvwxyz12345?test=1"));
 }
}
