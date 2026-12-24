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

### Check your setup

Run `mvn -v` to confirm Maven uses JDK 21. Run `ollama list` on the machine hosting Ollama and check that your chosen model appears. The defaults work with a local server and the model downloaded above.

| Environment variable | Default | Startup check |
| --- | --- | --- |
| `OLLAMA_BASE_URL` | `http://localhost:11434` | Use an HTTP or HTTPS URL with a host and an optional port from 1 to 65535. Leave out query strings and fragments. |
| `OLLAMA_MODEL` | `llama3.2:3b` | Use a nonempty model name without spaces. Include the tag shown by `ollama list`. |

For example, if Ollama listens on port 11435, set the URL before starting the app. In PowerShell, run:

```powershell
$env:OLLAMA_BASE_URL = "http://localhost:11435"
mvn spring-boot:run
```

In Bash or Zsh, run:

```sh
OLLAMA_BASE_URL=http://localhost:11435 mvn spring-boot:run
```

In IntelliJ, set the same variables in the run configuration for `TicketApplication`. Restart after changes. An empty override can cause startup to fail. Remove the override to use its default.

Startup checks the settings locally. To verify connectivity and model availability, run the [optional Ollama smoke test](#optional-ollama-smoke-test).

## Check the API from a terminal

Start Spring Boot, then open a second terminal. In Bash or Zsh, send a blank ticket first.

```sh
curl -i -H 'Content-Type: application/json' -d '{"complaint":"   "}' http://localhost:8080/tickets/classify
```

HTTP 400 with `COMPLAINT_REQUIRED` confirms that the API is reachable and validation works. This request skips Ollama. Now send a valid complaint to exercise the model.

```sh
curl -i -H 'Content-Type: application/json' -d '{"complaint":"I was billed twice for the same order."}' http://localhost:8080/tickets/classify
```

In PowerShell, send the same valid ticket with the built-in REST client.

```powershell
$body = @{ complaint = 'I was billed twice for the same order.' } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri 'http://localhost:8080/tickets/classify' -ContentType 'application/json' -Body $body
```

Expect HTTP 200 with a category and summary. The intended label is `BILLING`. If the blank request works and the valid one returns 502, [check the model connection and response](#troubleshooting-http-502).

In an IDE with an HTTP client, open [tickets.http](tickets.http) and run individual requests. Each heading gives the expected result.

## Try it in Postman

Import ticket-classifier.postman_collection.json. Start with **Duplicate charge** and click **Send**. Open **Test Results** to see the checks for that response. To try your own ticket, duplicate a successful example, give it a unique name and edit the complaint in **Body → raw → JSON**. The collection uses the original request names to select expected labels and errors.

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

### Run the collection

Start the Spring Boot app and Ollama, then run the collection once with the default examples. The nine classification requests each check HTTP status and format, the allowed category, summary text and the expected label. If only the label check fails, compare the prediction with the ticket and the category guide below.

The **Request validation** folder runs independently with just the Spring Boot app. It checks blank text, malformed JSON, an unsupported content type and a 4,001-character complaint. Each request checks the expected HTTP error and its problem details. The oversized request generates its text before sending.

With Newman installed, run the same checks from the project directory.

```sh
newman run ticket-classifier.postman_collection.json
newman run ticket-classifier.postman_collection.json --folder "Request validation"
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

### When a ticket mentions several issues

The prompt asks Ollama to prioritize what the customer wants done. A late order can lead to a tracking request or a refund request. If the customer gives no explicit priority, the first unresolved issue wins a tie. A vague complaint gets `OTHER` when there is too little information to identify a problem.

Try these additional requests in Postman and compare the returned `category` with the expected label.

| Postman request | Expected category | Reason |
| --- | --- | --- |
| Locate a paid order | `DELIVERY` | The customer wants tracking information. |
| Refund a late order | `BILLING` | The customer requests a refund. |
| Resolved payment issue | `ACCOUNT` | The login problem remains open. |
| Two open issues | `DELIVERY` | Both issues are open and the delivery issue comes first. |
| Unclear issue | `OTHER` | There is too little information to identify a specific issue. |

These are instructions for the model. The API validates the returned label, so a valid label can still be the wrong choice for a particular complaint.

The automated tests supply a known model reply for each category and verify that the API returns the matching label and summary. Run the Postman requests with Ollama to check how the model itself chooses a label.

## Checking a summary

Try this complaint in Postman.

```json
{"complaint":"My parcel is five days late. Can I get my ₹80 shipping fee back?"}
```

A useful summary would be “Customer reports a five-day delivery delay and requests a refund of the ₹80 shipping fee.” It preserves the amount and delay. Saying “The ₹80 refund was issued” would invent an outcome.

The prompt asks for one short sentence and tells the model to omit personal identifiers. Check those details against the ticket when reviewing live replies. Java normalizes whitespace into a single line and requires at least one Unicode letter. A summary made entirely of symbols, numbers or invisible formatting, or one containing a remaining control character, produces HTTP 502 with `CLASSIFICATION_FAILED`.

## How it works

1. TicketController checks that the complaint contains text and is at most 4,000 characters long.
2. TicketClassifier passes category definitions as system instructions and the complaint as a user message to Spring AI's ChatClient.
3. Ollama generates the classification. Spring AI maps the answer to TicketClassification, a Java record. The enum limits the category values, and the record checks the summary.
4. Spring MVC returns JSON. A model connection or response error returns HTTP 502.

## Troubleshooting the API connection

Your client connects to Spring Boot on port 8080 by default. Spring Boot then connects to Ollama on port 11434.

| Symptom | What to check |
| --- | --- |
| Connection refused | Check that Spring Boot finished starting. Match the client URL to the port in the startup log. |
| HTTP 404 | Check the path `/tickets/classify` and confirm the URL points to Spring Boot. |
| HTTP 405 | Use POST. Opening the URL in a browser address bar sends GET. |
| Port 8080 already in use | Start the app on a free port and update the client URL as shown below. |

For example, run Spring Boot on port 8081 from the project root.

```sh
mvn spring-boot:run "-Dspring-boot.run.arguments=--server.port=8081"
```

Set `baseUrl` to `http://localhost:8081` in either Postman collection or edit `@baseUrl` in [tickets.http](tickets.http). For the terminal examples, replace port 8080 with 8081. Keep `OLLAMA_BASE_URL` pointed at the model server.

To check the new port without invoking the model, run:

```sh
newman run ticket-classifier.postman_collection.json --folder "Request validation" --env-var "baseUrl=http://localhost:8081"
```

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

## Troubleshooting HTTP 502

Look at the `code` field in the response from `POST /tickets/classify`.

| Code | What to check |
| --- | --- |
| `OLLAMA_UNAVAILABLE` | Run `ollama list` on the machine hosting Ollama. Start Ollama if needed and check that the app can reach `OLLAMA_BASE_URL`. If the service is busy, try again later. |
| `OLLAMA_REQUEST_REJECTED` | Check the server URL and compare `OLLAMA_MODEL` with the names in `ollama list`. For the default model, run `ollama pull llama3.2:3b` if it is missing. |
| `CLASSIFICATION_FAILED` | The app could not produce a valid classification. Try a sample ticket and check that the model supports JSON output with a valid category and a readable text summary. |

Spring AI retries a transient server error such as HTTP 503 once after 250 ms. A missing model (HTTP 404) or an invalid classification gets one attempt. The retry delay controls the wait between attempts, separate from the time each model call takes.

## Optional Ollama smoke test

Start Ollama and check that `ollama list` shows the configured chat model. From the project root, run:

```sh
mvn -Dtest=OllamaSmokeIT test
```

The test starts Spring Boot on a temporary port and sends four fictional complaints to `POST /tickets/classify`. It uses the first ticket for each category in `evaluation/tickets.json`. Only the complaint goes to the endpoint. The test compares the returned category with the expected label and checks that the summary contains text. Each case has a 120-second timeout, including model loading.

- **Four passes** confirm that the four sample predictions matched. Use the larger evaluation set below to check more cases.
- **A label mismatch** shows the ticket ID, model, expected category and actual prediction. Look up that ID in the evaluation file to review the complaint.
- **HTTP 502** includes an error code. See [Troubleshooting HTTP 502](#troubleshooting-http-502).
- **A timeout on the first request** can happen during a cold start. Load the model in Ollama and rerun the test.

The regular `mvn test` command runs the offline suite. Use `OLLAMA_BASE_URL` and `OLLAMA_MODEL` to select the server and model for the optional test.

## Evaluate the classifier on synthetic tickets

[The evaluation set](evaluation/tickets.json) contains 16 fictional complaints, four per category. T09 and T10 both describe a lost order. T09 asks for money back (`BILLING`), while T10 asks for another shipment (`DELIVERY`).

With the app and Ollama running, run this command from the project root.

```sh
newman run evaluation/evaluate.postman_collection.json -d evaluation/tickets.json
```

In Postman, import the [evaluation collection](evaluation/evaluate.postman_collection.json), open the collection runner, select `evaluation/tickets.json` as the data file and run all 16 iterations. Only the complaint goes to the API. The runner keeps the ID and expected category for scoring.

Each case checks the response and compares the returned category with the reference label on HTTP 200. Count matching labels out of 16 and report failed requests separately. For example, 14 correct labels, one mismatch and one HTTP error give 14/16 successful classifications (87.5%). This is an illustrative calculation. Record the model and prompt version when comparing runs. Review summary accuracy manually because the runner only checks for text.

## Test

Run `mvn test`. The evaluation data check verifies unique IDs and complaints, valid labels, length limits and equal category counts. The tests start a small local HTTP server that imitates Ollama, so you can test the entire request and response path without downloading a model. Use the Postman examples to evaluate real model predictions.
