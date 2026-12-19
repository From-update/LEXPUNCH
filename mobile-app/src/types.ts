export interface UserProfile {
  userId: string;
  companyId: string | null;
  companyName: string | null;
  companyTimezone: string;
  employeeId: string | null;
  employeeCode: string | null;
  fullName: string;
  email: string;
  phone: string | null;
  branchName: string | null;
  departmentName: string | null;
  faceEnrollmentStatus: 'NOT_ENROLLED' | 'INVITED' | 'ENROLLED' | 'REVOKED';
  roles: string[];
}

export interface ShiftInfo {
  id: string;
  name: string;
  shiftType: string;
  startTime: string;
  endTime: string;
  overnight: boolean;
  gracePeriodMinutes: number;
  breakDurationMinutes: number;
}

export interface EmployeeDashboard {
  employeeId: string;
  employeeCode: string;
  employeeName: string;
  companyName: string;
  companyTimezone: string;
  branchName: string | null;
  todayDate: string;
  assignedShift: ShiftInfo | null;
  currentStatus: string;
  currentPunchState: 'NOT_CHECKED_IN' | 'CHECKED_IN' | 'ON_BREAK' | 'CHECKED_OUT';
  checkInTime: string | null;
  checkOutTime: string | null;
  totalWorkMinutes: number;
  totalBreakMinutes: number;
  lateMinutes: number;
  overtimeMinutes: number;
  monthlyPresentDays: number;
  monthlyAbsentDays: number;
  monthlyLateCount: number;
  nextRecommendedAction: 'CHECK_IN' | 'CHECK_OUT' | 'BREAK_END' | 'COMPLETED';
}

export interface AttendanceRecord {
  id: string;
  attendanceDate: string;
  status: string;
  currentPunchState: string;
  firstCheckInAt: string | null;
  lastCheckOutAt: string | null;
  totalWorkMinutes: number;
  totalBreakMinutes: number;
  lateMinutes: number;
  overtimeMinutes: number;
}

export interface LeaveTypeItem {
  id: string;
  name: string;
  code: string;
  paid: boolean;
  annualAllowanceDays: number;
  requiresDocument: boolean;
}

export interface LeaveRequestItem {
  id: string;
  leaveTypeName: string;
  leaveTypeCode: string;
  startDate: string;
  endDate: string;
  totalDays: number;
  halfDay: boolean;
  reason: string;
  status: 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED';
  reviewerRemarks: string | null;
  createdAt: string;
}

export interface NotificationItem {
  id: string;
  title: string;
  body: string;
  category: string;
  read: boolean;
  createdAt: string;
}

export interface QueuedOfflinePunch {
  idempotencyKey: string;
  punchType: 'CHECK_IN' | 'CHECK_OUT' | 'BREAK_START' | 'BREAK_END';
  clientCapturedAt: string;
  latitude: number;
  longitude: number;
  gpsAccuracyMeters: number;
  mockLocationDetected: boolean;
  deviceIdentifier: string;
  framesB64: string[];
  notes?: string;
  localStatus: 'PENDING' | 'SYNCED' | 'UNDER_REVIEW' | 'REJECTED';
  serverMessage?: string;
}
