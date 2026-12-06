#!/bin/bash
# usage: deploy.sh NAME NSID ADMIN_PASSWORD_ENV_NAME
CF=$(cat ~/.vault/cloudflare*/password); A=843ac166c4e6cbd56ca8fa483f4d9994
echo "{\"main_module\":\"worker.js\",\"compatibility_date\":\"2024-11-01\",\"bindings\":[{\"type\":\"kv_namespace\",\"name\":\"SCREEN\",\"namespace_id\":\"$2\"},{\"type\":\"inherit\",\"name\":\"ADMIN_PASSWORD\"}]}" > /tmp/m.json
curl -s -X PUT -H "Authorization: Bearer $CF" -F 'metadata=@/tmp/m.json;type=application/json' -F 'worker.js=@dist/worker.js;type=application/javascript+module;filename=worker.js' https://api.cloudflare.com/client/v4/accounts/$A/workers/scripts/$1 | jq -c '{success,errors}'
