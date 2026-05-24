const functions = require("firebase-functions");
const admin = require("firebase-admin");
admin.initializeApp();

exports.twilioSmsWebhook = functions.https.onRequest(async (req, res) => {
    // 1. Validate request method (Twilio sends webhooks via POST)
    if (req.method !== "POST") {
        res.status(405).send("Method Not Allowed");
        return;
    }

    // 2. Retrieve the incoming SMS details sent by Twilio (form urlencoded parsing is handled automatically)
    const fromNumber = req.body.From;
    const toNumber = req.body.To;
    const messageBody = req.body.Body;

    if (!fromNumber || !toNumber || !messageBody) {
        console.error("Missing webhook parameters:", req.body);
        res.status(400).send("<Response></Response>");
        return;
    }

    console.log(`Processing inbound SMS from: ${fromNumber} to: ${toNumber}`);

    try {
        // 3. Query Firestore to find the user registered to this virtual phone number
        const userSnapshot = await admin.firestore()
            .collection("users")
            .where("virtualNumber", "==", toNumber)
            .limit(1)
            .get();

        if (userSnapshot.empty) {
            console.warn(`No registered user found for virtual number: ${toNumber}`);
            res.status(404).type("text/xml").send("<Response></Response>");
            return;
        }

        const userDoc = userSnapshot.docs[0];
        const deviceToken = userDoc.data().deviceToken;

        // 4. Persist the SMS message in the user's conversation subcollection
        const messageData = {
            sender: fromNumber,
            content: messageBody,
            timestamp: admin.firestore.FieldValue.serverTimestamp()
        };

        await userDoc.ref.collection("messages").add(messageData);
        console.log(`Persisted message under user: ${userDoc.id}`);

        // 5. Send a free high-priority data push notification via FCM to wake up the app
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

            await admin.messaging().send(payload);
            console.log(`FCM wakeup ping dispatched to device token`);
        } else {
            console.warn(`No active FCM device token stored for user: ${userDoc.id}`);
        }

        // 6. Respond to Twilio with an empty TwiML response to prevent billing costs
        res.type("text/xml");
        res.send("<Response></Response>");
    } catch (error) {
        console.error("Error executing Twilio webhook logic:", error);
        res.status(500).type("text/xml").send("<Response></Response>");
    }
});
