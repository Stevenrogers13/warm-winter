# Warm Winter

A community winter drive where NGOs post what they need, donors and bakeries step in, and every pledge and every claim is counted exactly once. Nothing gets double-booked, and no money is ever handled.

Built for **AWS Winter Hacks 2026** (WeMakeDevs x AWS Builder Center). Team: SECRET_SANTA.

- **Live site:** https://main.d3f7l6f4g2tn3u.amplifyapp.com
- **Demo video:** [ADD YOUTUBE LINK HERE]
- **API base URL:** https://oduan0qb32.execute-api.ap-southeast-2.amazonaws.com/Prod

> The data on the live site is fictional demo data. Names, NGOs and contact details are made up.

---

## The problem

Every winter, NGOs run out of blankets and warm clothes while bakeries throw away good food at closing time and ordinary people do not know whom to give to. Donation drives often fail in small ways: two donors send the same thing, a box of food is claimed twice, or a request stays open long after it was met.

## What Warm Winter does

| Feature | How it works |
|---|---|
| **Needs and pledges** | An NGO posts a need with a count (blankets, warm clothing, food, other). Donors pledge items and the count drops instantly. At zero the need is fulfilled and leaves the open list. |
| **Bakery leftovers** | A bakery lists leftovers with quantity, allergens and a collect-by time. The first NGO to claim gets it. Expired listings disappear. |
| **Offers from anyone** | A person, bakery, business or NGO with surplus can offer items without waiting for a request. The first NGO to claim gets the offer. Food must be sealed, packaged and have an expiry date. |
| **Santa's Wishlist** | NGOs share anonymous children's wishes (age group, interests, suggested gifts and a most-wished-for gift). Donors pick a gift, or let the site pick a child for them. |
| **Spin the wheel** | Can't decide? Spin a wheel of open needs, bakery boxes, offers and wishes, with a surprise slice. |
| **Filters and urgency** | Category chips, area filter and needed-by dates, with urgent items highlighted and listed first. |
| **WhatsApp sharing** | Every card has a share button. |

### Privacy and safety by design

- **No money.** Donors pledge items; the NGO arranges pickup or delivery.
- **Children are anonymous.** Wishes show only an age group, interests and gift ideas. No names, photos, videos or schools.
- **Contact details stay private.** A donor's contact is hidden in every list and is revealed only to the NGO that claims the offer.
- **Food safety.** Only sealed, packaged food within its expiry date can be offered. Bakery allergen details are entered by the bakery, with a check-with-the-bakery note.
- **Fair limits.** Individuals can pledge up to 20 items at a time, and the API is throttled.

---

## Architecture

```mermaid
flowchart LR
    U[Donor, NGO or bakery<br/>in a browser] --> A[AWS Amplify<br/>static site]
    A -->|HTTPS + JSON| G[Amazon API Gateway<br/>REST API with throttling]
    G --> L[AWS Lambda<br/>Java 21 + Spring Boot<br/>SnapStart]
    L --> D1[(DynamoDB<br/>NeedsTable)]
    L --> D2[(DynamoDB<br/>PledgesTable)]
    L --> D3[(DynamoDB<br/>ListingsTable)]
    L --> D4[(DynamoDB<br/>OffersTable)]
    L -.logs.-> C[Amazon CloudWatch]
    S[AWS SAM / CloudFormation] -.deploys.-> G
    S -.deploys.-> L
    S -.deploys.-> D1
```

### AWS services used

| Service | What it does here |
|---|---|
| **AWS Lambda** | Runs the whole API (Java 21, Spring Boot) with **SnapStart** to cut cold starts. |
| **Amazon API Gateway** | Public REST API, with rate and burst throttling. |
| **Amazon DynamoDB** | Four on-demand tables: needs, pledges, bakery listings, offers. |
| **AWS Amplify Hosting** | Serves the static website over HTTPS. |
| **AWS CloudFormation via AWS SAM** | The whole backend is infrastructure as code in one `template.yaml`. |
| **Amazon CloudWatch** | Logs and metrics for the Lambda function and API. |
| **AWS IAM** | Least-privilege access: the function can only use its own tables (SAM policy templates). |

AWS open-source tools used: **AWS SAM CLI**, **aws-serverless-java-container** (Spring Boot on Lambda) and the **AWS SDK for Java v2**.

---

## The part that matters most: no double-booking

Both important actions are a single atomic DynamoDB operation, so two people acting at the same moment can never both win.

- **Pledge:** one `TransactWriteItems` call lowers the remaining count (`qtyRemaining = qtyRemaining - :q`) with the condition `qtyRemaining >= :q`, and writes the pledge record in the same transaction. If the count is too low, nothing is written and the API returns **409 Conflict**.
- **Claim (bakery box or offer):** one `UpdateItem` with the condition `status = AVAILABLE` and the item not yet expired. The first claim succeeds; any later claim gets **409 Conflict**.

I tested both live: a pledge larger than the remaining count and a second claim on the same item each returned 409.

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
| `POST /needs/{id}/pledges` | Pledge items (atomic) |
| `POST /listings` | Bakery lists leftovers |
| `GET /listings?excludeAllergen=gluten` | Available boxes, optionally hiding an allergen |
| `POST /listings/{id}/claim` | NGO claims a box (atomic) |
| `POST /offers` | Anyone offers items |
| `GET /offers?area=Howrah&category=TOYS` | Available offers |
| `POST /offers/{id}/claim` | NGO claims an offer (atomic); response includes the donor's contact if they shared one |

---

## Project layout

```
backend/
  template.yaml          # SAM template: API, Lambda, four DynamoDB tables
  api/                   # Spring Boot application (Java 21)
frontend/
  index.html             # single-page site (vanilla JavaScript)
scripts/
  seed.ps1               # demo needs, wishes and bakery boxes
  seed-offers.ps1        # demo offers
```

## Run and deploy it yourself

Requirements: Java 21, Maven, AWS CLI, AWS SAM CLI, Docker.

```bash
cd backend
sam build
sam deploy --guided
```

Copy the `ApiUrl` output into the `API` constant at the top of the script in `frontend/index.html`, then host that file anywhere static, for example AWS Amplify. Optionally run the scripts in `scripts/` to load demo data.

No secrets are stored in this repository, and no access keys are used.

---

## AI tools used

I used **Claude (Anthropic)** as an AI assistant throughout: planning the architecture, explaining AWS concepts and helping to write and debug the Java backend, the SAM template, the frontend and this README. I ran, tested and deployed everything myself and made the product decisions.

## Credits

- **Built by:** Raghav (GitHub: Stevenrogers13, hackathon handle @raghav_132004), civil engineering student at IIEST Shibpur.
- **Design advice:** Swarnima Kumari gave design ideas and feedback, including the idea of suggesting a child's wish with pre-selected gift options. They did not write code.
- **Open-source libraries:** Spring Boot, aws-serverless-java-container, AWS SDK for Java v2. Fonts: Fraunces and Inter (Google Fonts, SIL Open Font License).
- Code is released under the MIT licence (see `LICENSE`).

## Roadmap

Ideas not built yet: area-based email or SMS alerts with Amazon SNS, text-only impact stories from NGOs after the season, sign-in with Amazon Cognito, private donor-to-NGO message threads, and Hindi and Bengali language options. Videos or photos of children are deliberately out of scope for privacy and consent reasons.
