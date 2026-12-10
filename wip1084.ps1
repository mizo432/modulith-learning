Set-Location 'C:\Users\hachi\IdeaProjects\modulith-learning'
git add -A
git commit -m 'wip: #1084 takt partial work (implement aborted on Windows)' 2>&1 | Select-Object -Last 1
git bundle create C:\Users\hachi\ml1084.bundle modulith-learning-1084 2>&1 | Select-Object -Last 1
Get-Item C:\Users\hachi\ml1084.bundle | ForEach-Object { "bundle bytes: $($_.Length)" }
