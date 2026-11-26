#!/bin/bash
#
# Copyright (C) 2016 The CyanogenMod Project
# Copyright (C) 2017-2020 The LineageOS Project
#
# SPDX-License-Identifier: Apache-2.0
#

set -e

DEVICE=star
VENDOR=xiaomi

# Load extract_utils and do some sanity checks
MY_DIR="${BASH_SOURCE%/*}"
if [[ ! -d "${MY_DIR}" ]]; then MY_DIR="${PWD}"; fi

ANDROID_ROOT="${MY_DIR}/../../.."

HELPER="${ANDROID_ROOT}/tools/extract-utils/extract_utils.sh"
if [ ! -f "${HELPER}" ]; then
    echo "Unable to find helper script at ${HELPER}"
    exit 1
fi
source "${HELPER}"

# Default to sanitizing the vendor folder before extraction
CLEAN_VENDOR=true

KANG=
SECTION=

while [ "${#}" -gt 0 ]; do
    case "${1}" in
        -n | --no-cleanup )
                CLEAN_VENDOR=false
                ;;
        -k | --kang )
                KANG="--kang"
                ;;
        -s | --section )
                SECTION="${2}"; shift
                CLEAN_VENDOR=false
                ;;
        * )
                SRC="${1}"
                ;;
    esac
    shift
done

if [ -z "${SRC}" ]; then
    SRC="adb"
fi
function blob_fixup() {
    case "${1}" in
        vendor/lib64/c2.dolby.client.so)
            "${PATCHELF}" --add-needed "libcodec2_hidl_shim.so" "${2}"
            ;;
        vendor/bin/hw/vendor.ozoaudio.media.c2@1.0-service)
            "${PATCHELF}" --replace-needed "libavservices_minijail_vendor.so" "libavservices_minijail.so" "${2}"
            "${PATCHELF}" --add-needed "lib-ozoaudio.so" "${2}"
            ;;
        vendor/lib64/libalAILDC.so | vendor/lib64/libalLDC.so | vendor/lib64/libalhLDC.so)
            for s in AHardwareBuffer_allocate AHardwareBuffer_describe AHardwareBuffer_lock AHardwareBuffer_release AHardwareBuffer_unlock; do
                "${PATCHELF}" --clear-symbol-version "${s}" "${2}"
            done
            ;;
        vendor/lib64/libanc_dc_plugin_xiaomi_v2.so)
            "${PATCHELF}" --add-needed "libc++_shared.so" "${2}"
            ;;
        vendor/lib64/libarcsoft_hdrplus_hvx_stub.so)
            for s in remote_handle_close remote_handle_invoke remote_handle_open; do
                "${PATCHELF}" --clear-symbol-version "${s}" "${2}"
            done
            ;;
        vendor/lib64/libarcsoft_super_night_raw.so | vendor/lib64/libmialgo_pureShot.so | vendor/lib64/libmialgo_rfs.so)
            for s in remote_handle64_close remote_handle64_invoke remote_handle64_open remote_register_buf_attr remote_session_control rpcmem_alloc rpcmem_free rpcmem_to_fd; do
                "${PATCHELF}" --clear-symbol-version "${s}" "${2}"
            done
            ;;
        vendor/lib64/libmisight.so)
            "${PATCHELF}" --add-needed "libjsoncpp_shim.so" "${2}"
            ;;
        vendor/lib64/hw/camera.qcom.so)
            "${PATCHELF}" --add-needed "libprocessgroup_shim.so" "${2}"
            "${PATCHELF}" --replace-needed "libtinyxml2.so" "libtinyxml2-v34.so" "${2}"
            ;;
        vendor/lib64/hw/com.qti.chi.override.so | vendor/lib64/libmialgoengine.so)
            "${PATCHELF}" --add-needed "libprocessgroup_shim.so" "${2}"
            sed -i "s|/system/lib64/libion.so|/vendor/lib64/libion.so|" "${2}"
            ;;
        vendor/lib64/libwa_sat.so)
            sed -i "s|/system/lib64\x00/\x00|/vendor/lib64\x00/\x00|" "${2}"
            ;;
        vendor/lib64/hw/camera.xiaomi.so)
            "${SIGSCAN}" -p "5e 07 00 94" -P "1F 20 03 D5" -f "${2}"
            ;;
        vendor/lib64/vendor.xiaomi.hardware.cameraperf@1.0-impl.so)
            "${SIGSCAN}" -p "21 00 80 52 7c 00 00 94" -P "21 00 80 52 1F 20 03 D5" -f "${2}"
            ;;
        vendor/etc/camera/mars_motiontuning.xml | vendor/etc/camera/star_motiontuning.xml)
            sed -i 's/xml=version/xml version/g' "${2}"
            ;;
        vendor/etc/camera/pureShot_parameter.xml)
            sed -i -E 's/=([0-9]+)>/="\1">/g' "${2}"
            ;;
        vendor/etc/audio_policy_configuration.xml | vendor/etc/audio/sku_lahaina/audio_policy_configuration.xml)
            sed -i 's/flags="AUDIO_OUTPUT_FLAG_VOIP_RX"/flags="AUDIO_OUTPUT_FLAG_DIRECT|AUDIO_OUTPUT_FLAG_VOIP_RX"/' "${2}"
            sed -i -e '/<item>Speaker Safe<\/item>/d' -e '/<devicePort tagName="Speaker Safe"/,/<\/devicePort>/d' -e '/<route type="mix" sink="Speaker Safe"/,+1d' "${2}"
            ;;
        vendor/lib/hw/audio.primary.star.so)
            for l in liba2dpoffload libbatterylistener libcirrusspkrprot libcomprcapture libexthwplugin libhdmiedid libhfp libsndmonitor libspkrprot libssrec; do
                sed -i "s|/vendor/lib/${l}.so|/odm/lib/${l}.so\x00\x00\x00|g" "${2}"
            done
            "${PATCHELF}" --replace-needed "libaudioroute.so" "libaudioroute-v34.so" "${2}"
            ;;
        odm/lib/liba2dpoffload.so | odm/lib/libbatterylistener.so | odm/lib/libcomprcapture.so | odm/lib/libexthwplugin.so | odm/lib/libhdmiedid.so | odm/lib/libhfp.so | odm/lib/libsndmonitor.so | odm/lib/libspkrprot.so | odm/lib/libssrec.so | vendor/lib/hw/sound_trigger.primary.lahaina.so | vendor/lib/libaudioroute_ext.so)
            "${PATCHELF}" --replace-needed "libaudioroute.so" "libaudioroute-v34.so" "${2}"
            ;;
        vendor/lib64/android.hardware.secure_element@1.0-impl.so)
            "${PATCHELF}" --remove-needed "android.hidl.base@1.0.so" "${2}"
            ;;
        vendor/lib64/mediadrm/libwvdrmengine.so | vendor/lib64/libwvhidl.so)
            "${PATCHELF}" --add-needed "libcrypto_shim.so" "${2}"
            ;;
    esac
}

# Initialize the helper
setup_vendor "${DEVICE}" "${VENDOR}" "${ANDROID_ROOT}" false "${CLEAN_VENDOR}"

extract "${MY_DIR}/proprietary-files.txt" "${SRC}" "${KANG}" --section "${SECTION}"

"${MY_DIR}/setup-makefiles.sh"
