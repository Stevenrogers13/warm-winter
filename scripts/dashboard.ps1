$ErrorActionPreference = "Stop"
$region = "ap-southeast-2"

$fn = aws lambda list-functions --region $region --query "Functions[?contains(FunctionName,'warm-winter-hello-ApiFunction')].FunctionName | [0]" --output text
$api = aws apigateway get-rest-apis --region $region --query "items[?contains(name,'warm-winter')].name | [0]" --output text
Write-Host "Function: $fn"
Write-Host "API: $api"

$body = @"
{
  "widgets": [
    { "type": "metric", "x": 0, "y": 0, "width": 12, "height": 6,
      "properties": { "title": "API requests", "region": "$region", "view": "timeSeries", "stacked": false, "period": 300,
        "metrics": [ ["AWS/ApiGateway", "Count", "ApiName", "$api", "Stage", "Prod", { "stat": "Sum" }] ] } },
    { "type": "metric", "x": 12, "y": 0, "width": 12, "height": 6,
      "properties": { "title": "API errors (4XX and 5XX)", "region": "$region", "view": "timeSeries", "stacked": false, "period": 300,
        "metrics": [ ["AWS/ApiGateway", "4XXError", "ApiName", "$api", "Stage", "Prod", { "stat": "Sum" }],
                     ["AWS/ApiGateway", "5XXError", "ApiName", "$api", "Stage", "Prod", { "stat": "Sum" }] ] } },
    { "type": "metric", "x": 0, "y": 6, "width": 12, "height": 6,
      "properties": { "title": "API latency (ms)", "region": "$region", "view": "timeSeries", "stacked": false, "period": 300,
        "metrics": [ ["AWS/ApiGateway", "Latency", "ApiName", "$api", "Stage", "Prod", { "stat": "Average" }],
                     ["AWS/ApiGateway", "Latency", "ApiName", "$api", "Stage", "Prod", { "stat": "p95" }] ] } },
    { "type": "metric", "x": 12, "y": 6, "width": 12, "height": 6,
      "properties": { "title": "Lambda invocations and errors", "region": "$region", "view": "timeSeries", "stacked": false, "period": 300,
        "metrics": [ ["AWS/Lambda", "Invocations", "FunctionName", "$fn", { "stat": "Sum" }],
                     ["AWS/Lambda", "Errors", "FunctionName", "$fn", { "stat": "Sum" }] ] } },
    { "type": "metric", "x": 0, "y": 12, "width": 24, "height": 6,
      "properties": { "title": "Lambda duration (ms)", "region": "$region", "view": "timeSeries", "stacked": false, "period": 300,
        "metrics": [ ["AWS/Lambda", "Duration", "FunctionName", "$fn", { "stat": "Average" }],
                     ["AWS/Lambda", "Duration", "FunctionName", "$fn", { "stat": "Maximum" }] ] } }
  ]
}
"@

$file = Join-Path $env:TEMP "dashboard.json"
Set-Content -Path $file -Value $body -Encoding ascii
aws cloudwatch put-dashboard --dashboard-name WarmWinter --dashboard-body "file://$file" --region $region
Write-Host "Dashboard created: WarmWinter"