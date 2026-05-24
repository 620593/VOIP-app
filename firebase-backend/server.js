require("dotenv").config();
const express = require("express");
const admin = require("firebase-admin");
const path = require("path");

const app = express();
const PORT = process.env.PORT || 3000;

// Initialize Firebase Admin SDK using your local service account key
const serviceAccount = require(path.join(__dirname, "service-account.json"));

admin.initializeApp({
  credential: admin.credential.cert(serviceAccount)
});

const db = admin.firestore();
const messaging = admin.messaging();

// Middlewares to parse form urlencoded bodies sent by Twilio
app.use(express.urlencoded({ extended: true }));
app.use(express.json());

// Inbound SMS Webhook endpoint (replicates Firebase Cloud Function)
app.post("/twilioSmsWebhook", async (req, res) => {
  const fromNumber = req.body.From;
  const toNumber = req.body.To;
  const messageBody = req.body.Body;

  if (!fromNumber || !toNumber || !messageBody) {
    console.warn("Received incomplete Twilio webhook payload:", req.body);
    res.status(400).type("text/xml").send("<Response></Response>");
    return;
  }

  console.log(`[SMS Webhook] From: ${fromNumber} | To: ${toNumber} | Msg: ${messageBody}`);

  try {
    // 1. Search for registered user in Firestore matching this virtual number
    const userSnapshot = await db
      .collection("users")
      .where("virtualNumber", "==", toNumber)
      .limit(1)
      .get();

    if (userSnapshot.empty) {
      console.warn(`No registered client user found for: ${toNumber}`);
      res.status(404).type("text/xml").send("<Response></Response>");
      return;
    }

    const userDoc = userSnapshot.docs[0];
    const deviceToken = userDoc.data().deviceToken;

    // 2. Persist the SMS message to Firestore
    const messageData = {
      sender: fromNumber,
      content: messageBody,
      timestamp: admin.firestore.FieldValue.serverTimestamp()
    };

    await userDoc.ref.collection("messages").add(messageData);
    console.log(`Message successfully saved under user: ${userDoc.id}`);

    // 3. Dispatch High-Priority FCM Wakeup ping to device
    if (deviceToken) {
      const payload = {
        token: deviceToken,
        data: {
          type: "INBOUND_SMS",
          sender: fromNumber,
          body: messageBody
        },
        android: {
          priority: "high"
        }
      };

      await messaging.send(payload);
      console.log("FCM push notification ping successfully sent.");
    } else {
      console.warn(`User ${userDoc.id} has no registered deviceToken`);
    }

    // 4. Respond to Twilio with empty TwiML XML
    res.type("text/xml");
    res.send("<Response></Response>");
  } catch (error) {
    console.error("Webhook processing failure:", error);
    res.status(500).type("text/xml").send("<Response></Response>");
  }
});

// Outbound SMS API (App triggers this to send text to other numbers)
app.post("/sendSms", async (req, res) => {
  const { to, body } = req.body;

  // Load credentials securely from .env file
  const TWILIO_ACCOUNT_SID = process.env.TWILIO_ACCOUNT_SID;
  const TWILIO_AUTH_TOKEN = process.env.TWILIO_AUTH_TOKEN;
  const TWILIO_NUMBER = process.env.TWILIO_PHONE_NUMBER;

  if (!TWILIO_ACCOUNT_SID || !TWILIO_AUTH_TOKEN || !TWILIO_NUMBER) {
    console.warn("Outbound SMS failed: Twilio credentials not configured in .env file");
    res.status(400).json({ success: false, error: "Twilio credentials not set in .env" });
    return;
  }

  console.log(`[Outbound SMS Request] Sending to: ${to} | Body: ${body}`);

  try {
    // Call the Twilio official SMS REST API securely via standard basicauth fetch
    const authString = Buffer.from(`${TWILIO_ACCOUNT_SID}:${TWILIO_AUTH_TOKEN}`).toString("base64");
    const response = await fetch(
      `https://api.twilio.com/2010-04-01/Accounts/${TWILIO_ACCOUNT_SID}/Messages.json`,
      {
        method: "POST",
        headers: {
          "Authorization": `Basic ${authString}`,
          "Content-Type": "application/x-www-form-urlencoded"
        },
        body: new URLSearchParams({
          From: TWILIO_NUMBER,
          To: to,
          Body: body
        })
      }
    );

    const data = await response.json();

    if (response.ok) {
      console.log(`Outbound SMS successfully sent via Twilio! SID: ${data.sid}`);
      res.json({ success: true, sid: data.sid });
    } else {
      console.error("Twilio API responded with error:", data);
      res.status(response.status).json({ success: false, error: data.message });
    }
  } catch (err) {
    console.error("Failed to connect to Twilio servers:", err);
    res.status(500).json({ success: false, error: err.message });
  }
});

app.listen(PORT, () => {
  console.log(`\n🚀 Zero-Cost SMS Local Gateway server running on port ${PORT}`);
  console.log(`👉 Inbound Webhook: http://localhost:${PORT}/twilioSmsWebhook`);
  console.log(`👉 Outbound Client:  http://localhost:${PORT}/sendSms\n`);
});

