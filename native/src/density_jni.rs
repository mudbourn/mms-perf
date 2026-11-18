use crate::density::{Ctx, Net, Vol};
use crate::program;
use jni::objects::{JByteArray, JClass, JIntArray};
use jni::sys::{jfloatArray, jint, jlong, jstring};
use jni::JNIEnv;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::sync::{Arc, Mutex};

static NETS: Mutex<Vec<Option<Arc<Net>>>> = Mutex::new(Vec::new());

fn lookup(handle: jlong) -> Option<Arc<Net>> {
    let nets = NETS.lock().ok()?;
    let slot = usize::try_from(handle.checked_sub(1)?).ok()?;
    nets.get(slot)?.clone()
}

// Returns the crate version to RustNative.version.
#[no_mangle]
pub extern "system" fn Java_info_mudbourn_mmsperf_worldgen_rust_RustNative_version(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    match env.new_string(env!("CARGO_PKG_VERSION")) {
        Ok(value) => value.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

// Parses a translated program and returns its handle, or 0 when it is malformed.
#[no_mangle]
pub extern "system" fn Java_info_mudbourn_mmsperf_worldgen_rust_RustNative_createDensity<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    program_bytes: JByteArray<'local>,
) -> jlong {
    let Ok(data) = env.convert_byte_array(&program_bytes) else {
        return 0;
    };
    let Ok(Some(net)) = catch_unwind(AssertUnwindSafe(|| program::parse(&data))) else {
        return 0;
    };
    let Ok(mut nets) = NETS.lock() else {
        return 0;
    };
    nets.push(Some(Arc::new(net)));
    nets.len() as jlong
}

#[no_mangle]
pub extern "system" fn Java_info_mudbourn_mmsperf_worldgen_rust_RustNative_freeDensity(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if let (Ok(mut nets), Some(slot)) = (NETS.lock(), handle.checked_sub(1)) {
        if let Some(entry) = usize::try_from(slot).ok().and_then(|s| nets.get_mut(s)) {
            *entry = None;
        }
    }
}

// Samples the root over the nine-int volume and returns the floats, or null on failure.
#[no_mangle]
pub extern "system" fn Java_info_mudbourn_mmsperf_worldgen_rust_RustNative_sampleDensity<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    handle: jlong,
    volume: JIntArray<'local>,
) -> jfloatArray {
    let Some(net) = lookup(handle) else {
        return std::ptr::null_mut();
    };
    let mut raw = [0i32; 9];
    if env.get_array_length(&volume).ok() != Some(9) || env.get_int_array_region(&volume, 0, &mut raw).is_err() {
        return std::ptr::null_mut();
    }
    let vol = Vol {
        sx: raw[0],
        sy: raw[1],
        sz: raw[2],
        min_x: raw[3],
        min_y: raw[4],
        min_z: raw[5],
        step_x: raw[6],
        step_y: raw[7],
        step_z: raw[8],
    };
    if vol.sx <= 0 || vol.sy <= 0 || vol.sz <= 0 || vol.step_x <= 0 || vol.step_y <= 0 || vol.step_z <= 0 {
        return std::ptr::null_mut();
    }
    let Ok(values) = catch_unwind(AssertUnwindSafe(|| {
        let mut ctx = Ctx::new();
        net.vol(&mut ctx, net.root, &vol)
    })) else {
        return std::ptr::null_mut();
    };
    let Ok(array) = env.new_float_array(values.len() as jint) else {
        return std::ptr::null_mut();
    };
    match env.set_float_array_region(&array, 0, &values) {
        Ok(()) => array.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}
