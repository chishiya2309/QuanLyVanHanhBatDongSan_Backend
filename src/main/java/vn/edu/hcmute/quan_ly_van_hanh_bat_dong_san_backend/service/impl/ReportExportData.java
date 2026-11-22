package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiringLeaseReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyAnalysis;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyDto.BuildingOccupancy;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyDto.RoomItem;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyDto.Warning;

import java.math.BigDecimal;
import java.util.List;

record ReportExportData(String area, String building, int totalRooms, int occupiedRooms, BigDecimal vacancyRate,
                        BigDecimal rentPotential, List<BuildingOccupancy> vacancyByBuilding, List<RoomItem> vacant,
                        List<Warning> vacancyWarnings, ExpiringLeaseReport leases, OccupancyAnalysis occupancy) {}
