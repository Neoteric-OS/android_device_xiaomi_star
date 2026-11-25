#
# Copyright (C) 2026 Neoteric OS
#
# SPDX-License-Identifier: Apache-2.0
#

# Stock configs must precede QTI component copies
$(call inherit-product, vendor/xiaomi/star/star-vendor.mk)

# Inherit from the Neoteric configuration.
$(call inherit-product, vendor/neoteric/target/product/neoteric-target.mk)

# Inherit from star device.
$(call inherit-product, device/xiaomi/star/device.mk)

# Device identifier
PRODUCT_DEVICE := star
PRODUCT_NAME := star
PRODUCT_BRAND := Xiaomi
PRODUCT_MODEL := M2102K1G
PRODUCT_MANUFACTURER := Xiaomi

PRODUCT_BUILD_PROP_OVERRIDES += \
    BuildDesc="star_global-user 14 UKQ1.240624.001 OS2.0.7.0.UKAMIXM release-keys" \
    BuildFingerprint=Xiaomi/star_global/star:14/UKQ1.240624.001/OS2.0.7.0.UKAMIXM:user/release-keys \
    DeviceName=star \
    DeviceProduct=star_global \
    SystemDevice=star \
    SystemName=star_global

PRODUCT_GMS_CLIENTID_BASE := android-xiaomi
