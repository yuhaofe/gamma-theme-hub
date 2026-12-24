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

/// Physical and logical display topology reported by Android `DisplayManager` / `DualScreenHelper`.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DisplayInfo {
    pub display_count: i32,
    pub has_secondary_display: bool,
    pub is_dual_stack_window: bool,
    pub current_display_id: i32,
    pub current_width: i32,
    pub current_height: i32,
    pub secondary_display_id: i32,
    pub secondary_width: i32,
    pub secondary_height: i32,
    pub secondary_name: String,
    pub presentation_active: bool,
    pub device_model: String,
}

impl Default for DisplayInfo {
    fn default() -> Self {
        Self {
            display_count: 1,
            has_secondary_display: false,
            is_dual_stack_window: false,
            current_display_id: 0,
            current_width: 0,
            current_height: 0,
            secondary_display_id: -1,
            secondary_width: 0,
            secondary_height: 0,
            secondary_name: String::new(),
            presentation_active: false,
            device_model: std::env::consts::OS.to_string(),
        }
    }
}

/// Payload synced to the secondary physical display (`ThemePreviewPresentation`) on 2-display devices.
#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SecondaryPreviewUpdate {
    pub enabled: bool,
    pub title: String,
    pub subtitle: String,
    pub region_tag: String,
    pub badges: String,
    pub status_text: String,
    pub progress_percent: i32,
    pub image_path: String,
}

#[cfg(target_os = "android")]
fn load_dual_screen_helper_class<'a>(
    env: &mut jni::JNIEnv<'a>,
    app_ctx: &jni::objects::JObject<'a>,
) -> std::result::Result<jni::objects::JClass<'a>, String> {
    use jni::objects::{JClass, JValue};

    let class_loader = env
        .call_method(app_ctx, "getClassLoader", "()Ljava/lang/ClassLoader;", &[])
        .map_err(|e| e.to_string())?
        .l()
        .map_err(|e| e.to_string())?;
    let class_name = env
        .new_string("com.yuhaofe.gammathemehub.DualScreenHelper")
        .map_err(|e| e.to_string())?;
    let cls_obj = env
        .call_method(
            &class_loader,
            "loadClass",
            "(Ljava/lang/String;)Ljava/lang/Class;",
            &[JValue::Object(&class_name)],
        )
        .map_err(|e| e.to_string())?
        .l()
        .map_err(|e| e.to_string())?;
    Ok(JClass::from(cls_obj))
}

#[cfg(target_os = "android")]
pub fn get_display_info() -> DisplayInfo {
    match get_android_display_info_json() {
        Ok(json) => serde_json::from_str(&json).unwrap_or_default(),
        Err(_) => DisplayInfo::default(),
    }
}

#[cfg(target_os = "android")]
fn get_android_display_info_json() -> std::result::Result<String, String> {
    use jni::objects::{JObject, JValue};

    let ctx = ndk_context::android_context();
    let vm = unsafe { jni::JavaVM::from_raw(ctx.vm().cast()) }.map_err(|e| e.to_string())?;
    let mut env = vm.attach_current_thread().map_err(|e| e.to_string())?;
    let app_ctx = unsafe { JObject::from_raw(ctx.context().cast()) };

    let helper_cls = load_dual_screen_helper_class(&mut env, &app_ctx)?;
    let res = env
        .call_static_method(
            helper_cls,
            "getDisplayInfoJson",
            "(Landroid/content/Context;)Ljava/lang/String;",
            &[JValue::Object(&app_ctx)],
        )
        .map_err(|e| {
            let _ = env.exception_clear();
            e.to_string()
        })?
        .l()
        .map_err(|e| e.to_string())?;

    let text: String = env
        .get_string((&res).into())
        .map_err(|e| e.to_string())?
        .into();
    Ok(text)
}

#[cfg(not(target_os = "android"))]
pub fn get_display_info() -> DisplayInfo {
    DisplayInfo::default()
}

#[cfg(target_os = "android")]
pub fn update_secondary_display(payload: &SecondaryPreviewUpdate) -> std::result::Result<bool, String> {
    use jni::objects::{JObject, JValue};

    let ctx = ndk_context::android_context();
    let vm = unsafe { jni::JavaVM::from_raw(ctx.vm().cast()) }.map_err(|e| e.to_string())?;
    let mut env = vm.attach_current_thread().map_err(|e| e.to_string())?;
    let app_ctx = unsafe { JObject::from_raw(ctx.context().cast()) };

    let helper_cls = load_dual_screen_helper_class(&mut env, &app_ctx)?;
    let j_title = env.new_string(&payload.title).map_err(|e| e.to_string())?;
    let j_subtitle = env.new_string(&payload.subtitle).map_err(|e| e.to_string())?;
    let j_region = env.new_string(&payload.region_tag).map_err(|e| e.to_string())?;
    let j_badges = env.new_string(&payload.badges).map_err(|e| e.to_string())?;
    let j_status = env.new_string(&payload.status_text).map_err(|e| e.to_string())?;
    let j_image = env.new_string(&payload.image_path).map_err(|e| e.to_string())?;

    let ok = env
        .call_static_method(
            helper_cls,
            "updateSecondaryDisplay",
            "(Landroid/content/Context;ZLjava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ILjava/lang/String;)Z",
            &[
                JValue::Object(&app_ctx),
                JValue::Bool(u8::from(payload.enabled)),
                JValue::Object(&j_title),
                JValue::Object(&j_subtitle),
                JValue::Object(&j_region),
                JValue::Object(&j_badges),
                JValue::Object(&j_status),
                JValue::Int(payload.progress_percent),
                JValue::Object(&j_image),
            ],
        )
        .map_err(|e| {
            let _ = env.exception_clear();
            e.to_string()
        })?
        .z()
        .map_err(|e| e.to_string())?;
    Ok(ok)
}

#[cfg(not(target_os = "android"))]
pub fn update_secondary_display(_payload: &SecondaryPreviewUpdate) -> std::result::Result<bool, String> {
    Ok(false)
}

#[cfg(target_os = "android")]
pub fn swap_hardware_displays() -> std::result::Result<bool, String> {
    use jni::objects::{JObject, JValue};

    let ctx = ndk_context::android_context();
    let vm = unsafe { jni::JavaVM::from_raw(ctx.vm().cast()) }.map_err(|e| e.to_string())?;
    let mut env = vm.attach_current_thread().map_err(|e| e.to_string())?;
    let app_ctx = unsafe { JObject::from_raw(ctx.context().cast()) };

    let helper_cls = load_dual_screen_helper_class(&mut env, &app_ctx)?;
    let ok = env
        .call_static_method(
            helper_cls,
            "swapHardwareDisplays",
            "(Landroid/content/Context;)Z",
            &[JValue::Object(&app_ctx)],
        )
        .map_err(|e| {
            let _ = env.exception_clear();
            e.to_string()
        })?
        .z()
        .map_err(|e| e.to_string())?;
    Ok(ok)
}

#[cfg(not(target_os = "android"))]
pub fn swap_hardware_displays() -> std::result::Result<bool, String> {
    Ok(false)
}

