# AI Support Ticket Classifier

Send a customer complaint to a Java REST API and get a suggested category and one-sentence summary. Spring AI connects the app to a local Ollama model. The app processes one ticket per request and stores no tickets.

## Run locally

Install JDK 21, Maven 3.9 and [Ollama](https://ollama.com/download). Start Ollama (open the desktop app, or run `ollama serve` in a separate terminal). Download the model once:

```sh
ollama pull llama3.2:3b
```

From the directory containing pom.xml:

```sh
mvn spring-boot:run
```

You can also open pom.xml as a project in IntelliJ, select JDK 21, and run TicketApplication. The first classification may take longer while Ollama loads the model.

## Try it in Postman

Import ticket-classifier.postman_collection.json. Start with **Duplicate charge** and click **Send**. To send your own ticket, edit the complaint in Body → raw → JSON.

| Setting | Value |
| --- | --- |
| Method | POST |
| URL | http://localhost:8080/tickets/classify |
| Content-Type | application/json |

Request:

```json
{"complaint":"Money left my account two times for one order."}
```

Example response (the model chooses the wording):

```json
{"category":"BILLING","summary":"Customer reports being charged twice for one order."}
```

## Choosing a category

Try each request in the Postman collection and compare the returned category with the examples below.

| Postman request | Expected category | What the customer needs |
| --- | --- | --- |
| Duplicate charge | `BILLING` | Help with a payment, charge or refund |
| Late delivery | `DELIVERY` | Help tracking or receiving a shipment |
| Account access | `ACCOUNT` | Help signing in or accessing a profile |
| Feature request | `OTHER` | A change to the product or another issue outside the first three categories |

For example, “Money left my account twice” describes a payment problem (`BILLING`). “I cannot sign in to my account” describes an access problem (`ACCOUNT`). The word “account” appears in both.

The automated tests supply a known model reply for each category and verify that the API returns the matching label and summary. Run the Postman requests with Ollama to check how the model itself chooses a label.

## How it works

1. TicketController checks that the complaint contains text and is at most 4,000 characters long.
2. TicketClassifier passes category definitions as system instructions and the complaint as a user message to Spring AI's ChatClient.
3. Ollama generates the classification. Spring AI maps the answer to TicketClassification, a Java record. The enum limits the category values, and the record checks the summary.
4. Spring MVC returns JSON. A model connection or response error returns HTTP 502. For a 502, check that Ollama is running and that `ollama list` shows the configured model.

## Fixing request errors

If you send `{"complaint":""}`, the API returns HTTP 400 with an `application/problem+json` body.

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "Enter a nonblank complaint.",
  "instance": "/tickets/classify",
  "code": "COMPLAINT_REQUIRED"
}
```

Use `code` in client logic and show `detail` to the person submitting the ticket.

| HTTP status | Code | How to fix the request |
| --- | --- | --- |
| 400 | `COMPLAINT_REQUIRED` | Include a complaint with at least one non-whitespace character. |
| 400 | `COMPLAINT_TOO_LONG` | Shorten the complaint to 4,000 characters or fewer. |
| 400 | `INVALID_REQUEST_BODY` | Send one JSON object, for example `{"complaint":"My parcel is late."}`. |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | In Postman, select **Body → raw → JSON** to set `Content-Type` to `application/json`. |

The API rejects these requests before calling Ollama.

## Test

Run `mvn test`. The tests start a small local HTTP server that imitates Ollama, so you can test the entire request and response path without downloading a model. Use the Postman examples to evaluate real model predictions.

Set OLLAMA_MODEL to use another installed chat model. Set OLLAMA_BASE_URL if Ollama runs somewhere other than http://localhost:11434.
