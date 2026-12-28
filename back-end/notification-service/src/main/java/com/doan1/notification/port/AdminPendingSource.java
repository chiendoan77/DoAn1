package com.doan1.notification.port;

import com.doan1.api.AdminPendingCounts;

public interface AdminPendingSource {
  AdminPendingCounts snapshot(String authorization);
}
