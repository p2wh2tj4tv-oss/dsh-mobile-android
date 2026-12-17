package com.dshmobile.app.ui

import androidx.compose.runtime.Composable
import com.dshmobile.app.DshScreen
import com.dshmobile.app.DshViewModel

@Composable
fun DshMobileApp(vm: DshViewModel) {
    if (vm.screen == DshScreen.CONNECT) {
        ConnectScreen(
            initialUrl = vm.loginUrl.orEmpty(),
            onConnect = vm::connect,
            onCancel = if (vm.hasConnection) {
                { vm.openWeb() }
            } else {
                null
            },
            busy = vm.connecting,
            serverError = vm.connectError,
        )
    } else {
        DshWebScreen(vm)
    }
}
