$ErrorActionPreference = "Stop"
$api = "https://oduan0qb32.execute-api.ap-southeast-2.amazonaws.com/Prod"
$dot = " $([char]0x00B7) "

function Send($path, $body) {
  Invoke-RestMethod -Method Post -Uri "$api$path" -ContentType "application/json" -Body ($body | ConvertTo-Json -Depth 5)
}
function Day($n) { (Get-Date).AddDays($n).ToString("yyyy-MM-dd") }
function Hours($n) { (Get-Date).ToUniversalTime().AddHours($n).ToString("yyyy-MM-ddTHH:mm:ssZ") }

function NewNeed($ngo, $title, $desc, $cat, $area, $qty, $due) {
  Send "/needs" @{ ngoName=$ngo; title=$title; description=$desc; category=$cat; area=$area; quantity=$qty; neededBy=$due }
}
function Pledge($need, $name, $type, $qty, $mode) {
  Send "/needs/$($need.id)/pledges" @{ donorName=$name; donorType=$type; quantity=$qty; mode=$mode; gift=$null } | Out-Null
}
function NewWish($ngo, $age, $area, $interests, $ideas, $top, $due) {
  Send "/needs" @{ ngoName=$ngo; title="Wish for ages $age"; description=""; category="WISH"; area=$area; quantity=1; neededBy=$due; interests=$interests; suggestions=$ideas; topGift=$top } | Out-Null
}
function NewBox($bakery, $item, $qty, $allergens, $area, $when) {
  Send "/listings" @{ bakeryName=$bakery; item=$item; quantity=$qty; allergens=$allergens; area=$area; collectBy=$when } | Out-Null
}

Write-Host "Creating needs..."

$n1 = NewNeed "Sunrise Shelter Trust" "Blankets for the night shelter" "Thick blankets for people sleeping outdoors." "BLANKET" "Howrah" 120 (Day 5)
Pledge $n1 "Priya S." "INDIVIDUAL" 15 "PICKUP"
Pledge $n1 "Green Leaf Textiles" "BUSINESS" 40 "DELIVERY"

$n2 = NewNeed "Asha Learning Centre" "Sweaters for school children" "For: Kids${dot}Size: 5-10 yrs${dot}Condition: New or gently used" "CLOTHING" "Shibpur" 60 (Day 3)
Pledge $n2 "Ananya R." "INDIVIDUAL" 10 "PICKUP"
Pledge $n2 "Book Nook Cafe" "BUSINESS" 20 "DELIVERY"

$n3 = NewNeed "Sunrise Shelter Trust" "Warm jackets for men" "For: Adults${dot}Size: M, L${dot}Condition: New or gently used" "CLOTHING" "Barrackpore" 40 (Day 9)
Pledge $n3 "Imran K." "INDIVIDUAL" 5 "DELIVERY"

$n4 = NewNeed "Hope Kitchen" "Hot meal packets (sealed)" "Sealed, packaged meals within expiry date." "FOOD" "Salt Lake" 80 (Day 2)
Pledge $n4 "Annapurna Caterers" "BUSINESS" 50 "DELIVERY"

$n5 = NewNeed "Evergreen Elder Care" "Blankets for the old-age home" "Light, warm blankets for residents." "BLANKET" "Shibpur" 25 (Day 4)
Pledge $n5 "Rahul M." "INDIVIDUAL" 20 "PICKUP"

$n6 = NewNeed "Hope Kitchen" "Woollen socks and caps" "New or washed, in pairs." "OTHER" "Howrah" 100 (Day 6)
Pledge $n6 "Sneha D." "INDIVIDUAL" 12 "PICKUP"

$n7 = NewNeed "Asha Learning Centre" "Winter jackets for teenagers" "For: Kids${dot}Size: 12-16 yrs${dot}Condition: New only" "CLOTHING" "Barrackpore" 30 (Day 12)

Write-Host "Creating wishes..."

NewWish "Asha Learning Centre" "6-8" "Howrah" "Loves drawing and painting" @("Sweater","Colour pencils","Chocolates") "Colour pencils" (Day 8)
NewWish "Sunrise Shelter Trust" "9-11" "Shibpur" "Dreams of playing cricket" @("Cricket bat","Warm jacket","Storybook") "Warm jacket" (Day 7)
NewWish "Hope Kitchen" "4-6" "Salt Lake" "Loves toy trains and picture books" @("Picture book","Toy train","Woollen cap") "Picture book" (Day 10)
NewWish "Asha Learning Centre" "12-14" "Barrackpore" "Wants to be a scientist" @("Science kit","Sweater","Geometry box") "Science kit" (Day 6)
NewWish "Evergreen Elder Care" "7-9" "Howrah" "Loves music and singing" @("Hoodie","Chocolates","Mouth organ") "Hoodie" (Day 9)

Write-Host "Creating bakery boxes..."

NewBox "Golden Crust Bakery" "Mixed pastries (sealed boxes)" 12 @("gluten","milk","eggs") "Howrah" (Hours 5)
NewBox "Daily Loaf" "Whole wheat bread loaves" 20 @("gluten") "Salt Lake" (Hours 8)
NewBox "Sweet Tooth Bakes" "Packaged cookies" 30 @("gluten","milk","nuts") "Shibpur" (Hours 10)
NewBox "Oven Fresh" "Vegan oat buns" 15 @("gluten","soy") "Barrackpore" (Hours 26)
NewBox "Cake Corner" "Plain sponge slices" 24 @("gluten","milk","eggs") "Howrah" (Hours 48)

Write-Host "Done. Reload the site."