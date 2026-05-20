[Console]::InputEncoding = [System.Text.UTF8Encoding]::new()
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new()

$body = @{
    text = "傻福"
    scene = "family-chat"
    bizType = "im"
    userId = "tester-001"
    roomTopic = "家庭闲聊"
    replyToText = "你这孩子以后有福气"
    recentMessages = @("你这孩子以后有福气", "傻人有傻福嘛")
    contextTags = @("family", "blessing")
} | ConvertTo-Json -Depth 6

$bytes = [System.Text.Encoding]::UTF8.GetBytes($body)

Invoke-RestMethod `
  -Uri "http://localhost:8080/api/v1/moderation/test-word" `
  -Method Post `
  -ContentType "application/json; charset=utf-8" `
  -Body $bytes
