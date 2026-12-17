$ErrorActionPreference = "Stop"
$api = "https://oduan0qb32.execute-api.ap-southeast-2.amazonaws.com/Prod"

function Day($n) { (Get-Date).AddDays($n).ToString("yyyy-MM-dd") }

function NewOffer($name, $type, $item, $cat, $qty, $cond, $area, $expiry, $desc, $contact) {
  $body = @{
    donorName = $name; donorType = $type; item = $item; category = $cat; quantity = $qty
    itemCondition = $cond; area = $area; expiryDate = $expiry; description = $desc; contact = $contact
    sealedConfirmed = $(if ($cat -eq "FOOD") { $true } else { $null })
  } | ConvertTo-Json
  Invoke-RestMethod -Method Post -Uri "$api/offers" -ContentType "application/json" -Body $body | Out-Null
}

Write-Host "Creating offers..."

NewOffer "Priya S." "INDIVIDUAL" "Packed biscuits" "FOOD" 24 "SEALED_PACKED" "Howrah" (Day 60) "Sealed packets, unopened." "demo-priya@example.com"
NewOffer "Daily Loaf" "BAKERY" "Packaged bread loaves" "FOOD" 30 "SEALED_PACKED" "Salt Lake" (Day 2) "Baked today, sealed bags." "demo-dailyloaf@example.com"
NewOffer "Green Leaf Mart" "BUSINESS" "Instant noodle packs" "FOOD" 80 "SEALED_PACKED" "Shibpur" (Day 120) "Sealed cartons, unopened." "demo-greenleaf@example.com"
NewOffer "Imran K." "INDIVIDUAL" "Soft toys" "TOYS" 12 "GENTLY_USED" "Howrah" $null "Washed and clean." "demo-imran@example.com"
NewOffer "Ananya R." "INDIVIDUAL" "Story books for kids" "TOYS" 20 "GENTLY_USED" "Barrackpore" $null "Ages 4 to 10." "demo-ananya@example.com"
NewOffer "Book Nook Cafe" "BUSINESS" "Woollen sweaters" "CLOTHES" 25 "NEW" "Shibpur" $null "Assorted sizes, new with tags." "demo-booknook@example.com"
NewOffer "Rahul M." "INDIVIDUAL" "Winter jackets" "CLOTHES" 6 "GENTLY_USED" "Salt Lake" $null "Adult sizes M and L." "demo-rahul@example.com"
NewOffer "Hope Kitchen" "NGO" "Spare blankets" "BLANKETS" 15 "NEW" "Howrah" $null "We received more than we need." "demo-hopekitchen@example.com"

Write-Host "Done. Reload the site."