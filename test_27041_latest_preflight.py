#!/usr/bin/env python3
"""Change-aware reuse: only the exact last successful artifact, never recursive historical source or test replay."""
import hashlib,json,sys
import build_27041_incremental as b
R=b.R
b.exact(b.BASE,'27041_BASE_27040_FULL_APP.sha256','actual 27040 authority')
b.exact(R,'27041_BASE_27040_FULL_APP.sha256','actual 27040 live baseline')
b.exact(b.CAND,'27041_EXPECTED_FULL_APP.sha256','frozen 27041 successor')
with b.prior_zip() as z:
 def get(n):return z.read('photon_27040_outputs/'+n)
 mh=b.sha(R/'27041_BASE_27040_FULL_APP.sha256')
 assert get('27040_HOST_TEST_SOURCE_SEAL.txt').decode().strip()==mh
 rec=json.loads(get('27040_CURRENT_SHADER_EXECUTION.json'))
 assert rec['candidate_manifest_sha256']==mh
 assert rec['reused_executables_sha256']==b.sha(R/'27041_REUSED_EXECUTABLES.json')
 if (R/'compile_27040_shaders.sh').is_file():assert rec['compiler_sha256']==b.sha(R/'compile_27040_shaders.sh')
 for name,h in rec['receipts'].items():assert hashlib.sha256(get(name)).hexdigest()==h,name
 assert 'BUILD SUCCESSFUL' in get('27040_gradle_assemble.log').decode(errors='replace')
 print('PASS exact successful 27040 host, shader and Gradle receipts tied to verified source manifest; no historical recursion')
b.exact(b.CAND,'27041_EXPECTED_FULL_APP.sha256','frozen successor unchanged')
