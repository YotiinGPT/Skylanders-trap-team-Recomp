// SPDX-License-Identifier: MIT
// Android software-portal alpha: explicitly unavailable physical USB backend.
#include "portal/usb/usb_portal.h"
#include "portal/usb/xbox360_portal.h"
#include "portal/usb/winusb_portal_io.h"

namespace skylanders::portal {
const char* UnusablePortalDriver() { return nullptr; }
UsbPortal::UsbPortal() : traffic_("usb-unavailable", [](const std::string&) {}, 0) {}
UsbPortal::~UsbPortal() = default;
void UsbPortal::Write(const Report&) {}
Report UsbPortal::Read() { return {}; }
void UsbPortal::WriteAudio(std::span<const int16_t>) {}
int UsbPortal::LightsOff() { return 0; }
bool UsbPortal::FigurePresent() const { return false; }
std::vector<int> UsbPortal::PresentSlots() const { return {}; }
std::optional<std::pair<uint16_t, uint16_t>> UsbPortal::DetectedIdVariant(int) const {
    return std::nullopt;
}
std::optional<FigureData> UsbPortal::CachedFigureData(int) const { return std::nullopt; }
std::optional<FigureData> UsbPortal::DumpFigure(int, std::string* error) {
    if (error) *error = "Physical USB portal is not supported on Android";
    return std::nullopt;
}
Xbox360Portal::Xbox360Portal() = default;
Xbox360Portal::~Xbox360Portal() = default;
bool Xbox360Portal::Read(std::span<uint8_t>, uint32_t& bytes_read) {
    bytes_read = 0;
    return false;
}
bool Xbox360Portal::Write(std::span<const uint8_t>) { return false; }
}  // namespace skylanders::portal
