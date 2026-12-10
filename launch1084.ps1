$cmd = 'powershell -ExecutionPolicy Bypass -File C:\Users\hachi\IdeaProjects\modulith-learning\run1084.ps1'
$r = Invoke-CimMethod -ClassName Win32_Process -MethodName Create -Arguments @{ CommandLine = $cmd; CurrentDirectory = 'C:\Users\hachi\IdeaProjects\modulith-learning' }
"launched pid: $($r.ProcessId) return: $($r.ReturnValue)"
