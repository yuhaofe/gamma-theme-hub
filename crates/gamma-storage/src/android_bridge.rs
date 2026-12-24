//! Android storage permission bridge (`MANAGE_EXTERNAL_STORAGE` on Android 11+ / API 30+).
//!
//! Uses `ndk-context` + `jni` initialized by Native Shell's Android runtime.

use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StoragePermissionStatus {
    pub granted: bool,
    pub platform: String,
    pub api_level: i32,
    pub hint: String,
}

#[cfg(target_os = "android")]
pub fn check_storage_permission() -> StoragePermissionStatus {
    match check_android_all_files_access() {
        Ok((api_level, granted)) => StoragePermissionStatus {
            granted,
            platform: "android".to_string(),
            api_level,
            hint: if granted {
                "已获得所有文件访问权限，可直接写入 Themes 目录。".to_string()
            } else {
                "需要授予「所有文件访问权限」以直接写入内置存储或 SD 卡的 Themes 目录。".to_string()
            },
        },
        Err(err) => StoragePermissionStatus {
            granted: false,
            platform: "android".to_string(),
            api_level: 0,
            hint: format!("权限检测失败: {err}"),
        },
    }
}

#[cfg(not(target_os = "android"))]
pub fn check_storage_permission() -> StoragePermissionStatus {
    StoragePermissionStatus {
        granted: true,
        platform: std::env::consts::OS.to_string(),
        api_level: 0,
        hint: "桌面/测试环境默认具有本地目录读写权限。".to_string(),
    }
}

/// Opens the Android system settings screen to grant `MANAGE_EXTERNAL_STORAGE`.
#[cfg(target_os = "android")]
pub fn open_storage_permission_settings() -> std::result::Result<(), String> {
    use jni::objects::{JObject, JValue};

    let ctx = ndk_context::android_context();
    let vm = unsafe { jni::JavaVM::from_raw(ctx.vm().cast()) }.map_err(|e| e.to_string())?;
    let mut env = vm.attach_current_thread().map_err(|e| e.to_string())?;
    let app_ctx = unsafe { JObject::from_raw(ctx.context().cast()) };

    // Read package name: app_ctx.getPackageName()
    let pkg_jstr = env
        .call_method(&app_ctx, "getPackageName", "()Ljava/lang/String;", &[])
        .map_err(|e| e.to_string())?
        .l()
        .map_err(|e| e.to_string())?;
    let pkg: String = env
        .get_string((&pkg_jstr).into())
        .map_err(|e| e.to_string())?
        .into();

    let uri_str = env
        .new_string(format!("package:{pkg}"))
        .map_err(|e| e.to_string())?;
    let uri = env
        .call_static_method(
            "android/net/Uri",
            "parse",
            "(Ljava/lang/String;)Landroid/net/Uri;",
            &[JValue::Object(&uri_str)],
        )
        .map_err(|e| e.to_string())?
        .l()
        .map_err(|e| e.to_string())?;

    let action = env
        .new_string("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION")
        .map_err(|e| e.to_string())?;
    let intent = env
        .new_object(
            "android/content/Intent",
            "(Ljava/lang/String;Landroid/net/Uri;)V",
            &[JValue::Object(&action), JValue::Object(&uri)],
        )
        .map_err(|e| e.to_string())?;

    // FLAG_ACTIVITY_NEW_TASK = 0x10000000
    let _ = env
        .call_method(
            &intent,
            "addFlags",
            "(I)Landroid/content/Intent;",
            &[JValue::Int(0x1000_0000)],
        )
        .map_err(|e| e.to_string())?;

    let start_res = env.call_method(
        &app_ctx,
        "startActivity",
        "(Landroid/content/Intent;)V",
        &[JValue::Object(&intent)],
    );

    if start_res.is_err() {
        let _ = env.exception_clear();
        // Fallback to general all-files-access settings page.
        let fallback_action = env
            .new_string("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION")
            .map_err(|e| e.to_string())?;
        let fallback_intent = env
            .new_object(
                "android/content/Intent",
                "(Ljava/lang/String;)V",
                &[JValue::Object(&fallback_action)],
            )
            .map_err(|e| e.to_string())?;
        let _ = env
            .call_method(
                &fallback_intent,
                "addFlags",
                "(I)Landroid/content/Intent;",
                &[JValue::Int(0x1000_0000)],
            )
            .map_err(|e| e.to_string())?;
        env.call_method(
            &app_ctx,
            "startActivity",
            "(Landroid/content/Intent;)V",
            &[JValue::Object(&fallback_intent)],
        )
        .map_err(|e| e.to_string())?;
    }

    Ok(())
}

#[cfg(not(target_os = "android"))]
pub fn open_storage_permission_settings() -> std::result::Result<(), String> {
    Ok(())
}

#[cfg(target_os = "android")]
fn check_android_all_files_access() -> std::result::Result<(i32, bool), String> {
    let ctx = ndk_context::android_context();
    let vm = unsafe { jni::JavaVM::from_raw(ctx.vm().cast()) }.map_err(|e| e.to_string())?;
    let mut env = vm.attach_current_thread().map_err(|e| e.to_string())?;

    let api_level = env
        .get_static_field("android/os/Build$VERSION", "SDK_INT", "I")
        .map_err(|e| e.to_string())?
        .i()
        .map_err(|e| e.to_string())?;

    if api_level < 30 {
        return Ok((api_level, true));
    }

    let granted = env
        .call_static_method(
            "android/os/Environment",
            "isExternalStorageManager",
            "()Z",
            &[],
        )
        .map_err(|e| e.to_string())?
        .z()
        .map_err(|e| e.to_string())?;

    Ok((api_level, granted))
}
