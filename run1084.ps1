Set-Location 'C:\Users\hachi\IdeaProjects\modulith-learning'
$task = (Get-Content -Raw -Encoding UTF8 'task1084.txt') -replace '\s+',' '
takt -t "$task" -w development-core --provider claude-headless *> takt1084.log
