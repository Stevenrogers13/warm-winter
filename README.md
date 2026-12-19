# Warm Winter

A community winter drive where NGOs post what they need, donors and bakeries step in, and every pledge and every claim is counted exactly once. Nothing gets double-booked, and no money is ever handled.

Built for **AWS Winter Hacks 2026** (WeMakeDevs x AWS Builder Center). Team: SECRET_SANTA.

- **Live site:** https://main.d3f7l6f4g2tn3u.amplifyapp.com
- **Demo video:** [Watch the demo video](https://youtu.be/S3M3caNs4K4)
- **API base URL:** https://oduan0qb32.execute-api.ap-southeast-2.amazonaws.com/Prod

> The data on the live site is fictional demo data. Names, NGOs and contact details are made up.

---

## The problem

Every winter, NGOs run out of blankets and warm clothes while bakeries throw away good food at closing time and ordinary people do not know whom to give to. Donation drives often fail in small ways: two donors send the same thing, a box of food is claimed twice, or a request stays open long after it was met.

## What Warm Winter does

The home page is a Christmas tree. Each glowing bulb opens a part of the site, and the tree can be turned by dragging it.

| Feature | How it works |
|---|---|
| **Needs and pledges** | An NGO posts a need with a count (blankets, warm clothing, food, other). Donors pledge items and the count drops instantly. At zero the need is fulfilled and leaves the open list. NGOs can pledge to other NGOs' needs too. |
| **Pledge ticket** | After a pledge, the donor sees a ticket with a reference number (for example `WW-AB12CD34`), the item, the NGO, the pickup or delivery mode and the needed-by date. It can be shared on WhatsApp. |
| **Confirmation and receipt emails** | A donor can optionally leave an email. They get a confirmation with the same reference number, and a receipt when the NGO marks the pledge as received (Amazon SES). |
| **Bakery leftovers** | A bakery lists leftovers with quantity, allergens and a collect-by time. The first NGO to claim gets it. Expired listings disappear. |
| **Offers from anyone** | A person, bakery, business or NGO with surplus can offer items without waiting for a request. The first NGO to claim gets the offer. Food must be sealed, packaged and have an expiry date. |
| **Santa's Wishlist** | NGOs share anonymous children's wishes (age group, interests, suggested gifts and a most-wished-for gift). Donors never see a list of wishes. They open a gift box and one wish pops out, then they pick a gift. |
| **Area alerts** | Anyone can subscribe with an email and a town. New needs, wishes, bakery boxes and offers in that area are emailed to them (Amazon SNS with a per-subscriber filter). |
| **Impact stories** | After a need is fulfilled, the NGO shares a short thank-you story with a picture picked from six icons. No photo uploads, no child names. |
| **Donor and NGO views** | A switch at the top changes the site to a donor view (pledge, offer, open the gift box) or an NGO view (post needs and wishes, claim boxes and offers, mark pledges received, share stories). |
| **Spin the wheel** | Can't decide? Spin a wheel of open needs, bakery boxes, offers and wishes, with a surprise slice. |
| **Filters and urgency** | Category chips, area filter and needed-by dates, with urgent items highlighted and listed first. |
| **Accessibility** | A text-size button and a layout that works on phones. |

### Privacy and safety by design

- **No money.** Donors pledge items; the NGO arranges pickup or delivery.
- **Children are anonymous.** Wishes show only an age group, interests and gift ideas. No names, photos, videos or schools, and stories carry no child names or photos.
- **Contact details stay private.** A donor's contact is hidden in every list and is revealed only to the NGO that claims the offer.
- **Emails are optional and never shown.** A pledge email is used only to send that donor's confirmation and receipt. It is not displayed anywhere on the site.
- **Food safety.** Only sealed, packaged food within its expiry date can be offered. Bakery allergen details are entered by the bakery, with a check-with-the-bakery note.
- **Fair limits.** Individuals can pledge up to 20 items at a time, and the API is throttled.

---

## Architecture

```mermaid
flowchart LR
    U[Donor, NGO or bakery<br/>in a browser] --> A[AWS Amplify<br/>static site]
    A -->|HTTPS + JSON| G[Amazon API Gateway<br/>REST API with throttling]
    G --> L[AWS Lambda<br/>Java 21 + Spring Boot<br/>SnapStart]
    L --> D[(Amazon DynamoDB<br/>needs, pledges, listings,<br/>offers, stories)]
    L -->|area alerts| N[Amazon SNS<br/>filtered email topic]
    L -->|confirmations and receipts| E[Amazon SES]
    L -.logs.-> C[Amazon CloudWatch]
    S[AWS SAM / CloudFormation] -.deploys.-> G
    S -.deploys.-> L
    S -.deploys.-> D
    S -.deploys.-> N
```

### AWS services used

| Service | What it does here |
|---|---|
| **AWS Lambda** | Runs the whole API (Java 21, Spring Boot) with **SnapStart** to cut cold starts. |
| **Amazon API Gateway** | Public REST API, with rate and burst throttling. |
| **Amazon DynamoDB** | Five on-demand tables: needs, pledges, bakery listings, offers, stories. |
| **Amazon SNS** | One topic for area alerts. Each subscriber gets a filter policy on their area, so they only receive mail for their town. |
| **Amazon SES** | Sends the pledge confirmation and the receipt email to a donor who left an address. |
| **AWS Amplify Hosting** | Serves the static website over HTTPS. |
| **AWS CloudFormation via AWS SAM** | The whole backend is infrastructure as code in one `template.yaml`. |
| **Amazon CloudWatch** | Logs and metrics for the Lambda function and API. |
| **AWS IAM** | Least-privilege access: the function can only use its own tables, publish and subscribe on its own SNS topic, and send email through SES. |

AWS open-source tools used: **AWS SAM CLI**, **aws-serverless-java-container** (Spring Boot on Lambda) and the **AWS SDK for Java v2**.

---

## The part that matters most: no double-booking

Both important actions are a single atomic DynamoDB operation, so two people acting at the same moment can never both win.

- **Pledge:** one `TransactWriteItems` call lowers the remaining count (`qtyRemaining = qtyRemaining - :q`) with the condition `qtyRemaining >= :q`, and writes the pledge record in the same transaction. If the count is too low, nothing is written and the API returns **409 Conflict**.
- **Claim (bakery box or offer):** one `UpdateItem` with the condition `status = AVAILABLE` and the item not yet expired. The first claim succeeds; any later claim gets **409 Conflict**.
- **Mark received:** one `UpdateItem` with the condition that the pledge has no `receivedAt` yet, so a receipt can only be issued once.

Emails never block these actions: if SNS or SES fails, the pledge or post still succeeds and the failure is only logged.

I tested the pledge and claim paths live: a pledge larger than the remaining count and a second claim on the same item each returned 409.

### Performance

Measured on the deployed function (1024 MB, Java 21):

- Before SnapStart: first request about 15 s.
- With SnapStart: first request about 4.3 s, warm requests about 0.67 s.

---

## API

| Method and path | Purpose |
|---|---|
| `POST /needs` | NGO posts a need or a wish |
| `GET /needs` | Open needs (count remaining above zero) |
| `POST /needs/{id}/pledges` | Pledge items (atomic). Optional `email`. Returns the updated need and a ticket reference |
| `GET /pledges/pending` | Pledges an NGO has not yet marked as received (no emails are returned) |
| `POST /pledges/{needId}/{pledgeId}/received` | Marks a pledge received and emails the donor a receipt if they gave an address |
| `POST /listings` | Bakery lists leftovers |
| `GET /listings?excludeAllergen=gluten` | Available boxes, optionally hiding an allergen |
| `POST /listings/{id}/claim` | NGO claims a box (atomic) |
| `POST /offers` | Anyone offers items |
| `GET /offers?area=Howrah&category=TOYS` | Available offers |
| `POST /offers/{id}/claim` | NGO claims an offer (atomic); response includes the donor's contact if they shared one |
| `POST /alerts` | Subscribe an email to alerts for an area (SNS sends a confirmation email first) |
| `GET /stories` | Impact stories |
| `GET /stories/fulfilled` | Fulfilled needs that do not have a story yet |
| `POST /stories` | NGO shares a story for a fulfilled need (one per need) |

---

## Project layout

```
backend/
  template.yaml          # SAM template: API, Lambda, five DynamoDB tables, SNS topic, IAM
  api/                   # Spring Boot application (Java 21)
frontend/
  index.html             # single-page site (vanilla JavaScript)
scripts/
  seed.ps1               # demo needs, wishes and bakery boxes
  seed-offers.ps1        # demo offers
```

## Run and deploy it yourself

Requirements: Java 21, Maven, AWS CLI, AWS SAM CLI, Docker.

1. In Amazon SES, verify the email address you want to send from (SES starts in sandbox mode, see the limits below).
2. Build and deploy, passing that address as the sender:

```bash
cd backend
sam build
sam deploy --guided --parameter-overrides SenderEmail=you@example.com
```

3. Copy the `ApiUrl` output into the `API` constant at the top of the script in `frontend/index.html`, then host that file anywhere static, for example AWS Amplify. Optionally run the scripts in `scripts/` to load demo data.

No secrets are stored in this repository, no access keys are used, and the sender address is passed at deploy time and not committed.

---

## Honest limits

- **No sign-in yet.** The donor and NGO switch changes what the site shows, but it does not verify who you are. Anyone could switch to NGO view. Verified NGO accounts are the first thing to add after the hackathon.
- **Email works in the SES sandbox.** New SES accounts can only send to addresses that have been verified, so confirmations and receipts reach verified addresses only until production access is granted. Mail sent from a plain address without its own domain can also land in spam. A custom sending domain with DKIM would fix that.
- **Demo data is fictional.** The live site contains made-up names, NGOs and contact details.
- **Receipts are thank-you slips**, not tax documents.

## AI tools used

I used **Claude (Anthropic)** as an AI assistant throughout: planning the architecture, explaining AWS concepts and helping to write and debug the Java backend, the SAM template, the frontend and this README. I ran, tested and deployed everything myself and made the product decisions.

## Credits

- **Built by:** Raghav (GitHub: Stevenrogers13, hackathon handle @raghav_132004), civil engineering student at IIEST Shibpur.
- **Design advice:** Swarnima Kumari gave design ideas and feedback, including the idea of suggesting a child's wish with pre-selected gift options and the separate donor and NGO views. They did not write code.
- **Open-source libraries:** Spring Boot, aws-serverless-java-container, AWS SDK for Java v2. Fonts: Fraunces and Inter (Google Fonts, SIL Open Font License).
- Code is released under the MIT licence (see `LICENSE`).

## Roadmap

- Sign-in and verified NGO accounts with Amazon Cognito.
- A custom domain for SES, so emails come from a trusted sender and reach any donor.
- A home page that changes with the seasons, so the same platform can run drives all year.
- NGO photos of the items received (not of people) in impact stories.
- Private donor-to-NGO message threads.
- Hindi and Bengali language options.

Videos or photos of children are deliberately out of scope for privacy and consent reasons.
