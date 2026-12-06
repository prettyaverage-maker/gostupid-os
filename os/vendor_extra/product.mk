#
# GoStupidOS: LineageOS for the Nothing Phone (1), with GoStupid as the whole phone.
#
# LineageOS includes vendor/extra/product.mk from vendor/lineage/config/common.mk, so this
# folder customises the build without forking any LineageOS code. build.sh copies it into
# the source tree as vendor/extra.
#

GOSTUPIDOS_VERSION := 1.0

# GoStupid as a privileged system app, plus its permissions and the framework defaults
# that make it the phone, SMS and home app. GoStupid's Android.bp lists the LineageOS
# apps it replaces, so those are left out of the build.
PRODUCT_PACKAGES += \
    GoStupid \
    GoStupidFrameworkOverlay \
    privapp-permissions-gostupid.xml \
    gostupid-sysconfig.xml \
    signature-permissions-gostupid.xml

PRODUCT_SYSTEM_EXT_PROPERTIES += \
    ro.gostupid.version=$(GOSTUPIDOS_VERSION)
