package com.cramsan.hirsh

import com.cramsan.hirsh.network.ApiConfig

/** The backend the live tests use. `scripts/live-tests.sh` starts a clean one and sets this. */
val TEST_SERVER: String = System.getenv("E2E_SERVER_URL") ?: ApiConfig.BASE_URL
