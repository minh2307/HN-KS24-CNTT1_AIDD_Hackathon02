import { Fragment, useEffect, useState } from "react";
import {
  createRental,
  extendRental,
  fetchDevices,
  fetchHealth,
  fetchRentalExtensions,
  fetchRentals,
  fetchReturnReport,
  pickupRental,
  returnRental,
} from "./api/rentalsApi";

const INITIAL_FORM = {
  deviceId: "1",
  customerName: "",
  startDate: "2026-12-24",
  endDate: "2026-12-25",
};

const STATUS_LABELS = {
  RESERVED: "Đã đặt",
  PICKED_UP: "Đang thuê",
  RETURNED: "Đã trả",
  CANCELLED: "Đã huỷ",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

export default function App() {
  const [today, setToday] = useState("...");
  const [devices, setDevices] = useState([]);
  const [rentals, setRentals] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", date: "", category: "" });
  const [banner, setBanner] = useState(null);
  const [extendingId, setExtendingId] = useState(null);
  const [extendDate, setExtendDate] = useState("");
  const [openHistoryId, setOpenHistoryId] = useState(null);
  const [historyByRental, setHistoryByRental] = useState({});
  const [returningId, setReturningId] = useState(null);
  const [damageFeeInput, setDamageFeeInput] = useState("0");
  const [reportRange, setReportRange] = useState({ from: "2026-12-01", to: "2026-12-31" });
  const [report, setReport] = useState(null);

  async function refreshList(nextFilters = filters) {
    try {
      const [healthData, rentalsData] = await Promise.all([fetchHealth(), fetchRentals(nextFilters)]);
      setToday(healthData.today);
      setRentals(rentalsData.rentals);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
    fetchDevices()
      .then((data) => setDevices(data.devices))
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createRental({ ...form, deviceId: Number(form.deviceId) });
      setBanner({ type: "ok", text: `Đã tạo đơn #${data.rental.id}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    setFilters(next);
    refreshList(next);
  }

  async function handlePickup(id) {
    try {
      const data = await pickupRental(id);
      setBanner({ type: "ok", text: `Đã nhận máy đơn #${data.rental.id}` });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openExtend(rental) {
    setExtendingId(rental.id);
    setExtendDate(rental.endDate);
  }

  async function submitExtend(id) {
    try {
      const data = await extendRental(id, extendDate);
      setHistoryByRental((prev) => ({ ...prev, [id]: data.history || [] }));
      setOpenHistoryId(id);
      setExtendingId(null);
      setBanner({
        type: "ok",
        text: `Đã gia hạn đơn #${id} (phí lần này: ${money(data.fee)}, tổng gia hạn: ${money(data.rental.extensionFee)})`,
      });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function toggleHistory(id) {
    if (openHistoryId === id) {
      setOpenHistoryId(null);
      return;
    }
    try {
      const data = await fetchRentalExtensions(id);
      setHistoryByRental((prev) => ({ ...prev, [id]: data.history || [] }));
      setOpenHistoryId(id);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openReturn(rental) {
    setReturningId(rental.id);
    setDamageFeeInput("0");
  }

  async function submitReturn(id) {
    const trimmed = String(damageFeeInput).trim();
    if (!/^\d+$/.test(trimmed)) {
      setBanner({ type: "err", text: "Phí hư hỏng phải là số nguyên không âm" });
      return;
    }
    try {
      const data = await returnRental(id, Number(trimmed));
      const r = data.rental;
      setReturningId(null);
      setBanner({
        type: "ok",
        text: `Đã trả đơn #${r.id} · Phạt trễ: ${money(r.lateFee)} · Hư hỏng: ${money(r.damageFee)} · Hoàn cọc: ${money(r.refundAmount)} · Thu thêm: ${money(r.extraCharge)}`,
      });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleViewReport(event) {
    event.preventDefault();
    try {
      const data = await fetchReturnReport(reportRange.from, reportRange.to);
      setReport(data);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  return (
    <div>
      <h1>LensHub</h1>
      <div className="meta">Quản lý thuê thiết bị chụp ảnh · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn thuê</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.deviceId} onChange={(e) => setForm({ ...form, deviceId: e.target.value })}>
            {devices.map((device) => (
              <option key={device.id} value={device.id}>
                {device.name} ({money(device.dailyRate)}/ngày)
              </option>
            ))}
          </select>
          <input
            placeholder="Tên khách"
            value={form.customerName}
            onChange={(e) => setForm({ ...form, customerName: e.target.value })}
          />
          <span />
          <label>
            Từ ngày <input type="date" value={form.startDate} onChange={(e) => setForm({ ...form, startDate: e.target.value })} />
          </label>
          <label>
            Đến ngày <input type="date" value={form.endDate} onChange={(e) => setForm({ ...form, endDate: e.target.value })} />
          </label>
          <button type="submit">Tạo đơn</button>
        </form>
      </div>

      <div className="card">
        <div className="filter-row">
          <select value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <select value={filters.category} onChange={(e) => changeFilter("category", e.target.value)}>
            <option value="">Tất cả loại</option>
            <option value="CAMERA">Máy ảnh (CAMERA)</option>
            <option value="LENS">Ống kính (LENS)</option>
          </select>
          <label>
            Đang thuê vào ngày <input type="date" value={filters.date} onChange={(e) => changeFilter("date", e.target.value)} />
          </label>
        </div>
        <table>
          <thead>
            <tr>
              <th>ID</th><th>Thiết bị</th><th>Khách</th><th>Thời gian</th><th>Tiền thuê</th><th>Cọc</th><th>Trạng thái</th><th>Quyết toán</th><th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {rentals.map((rental) => {
              const canExtend = rental.status === "RESERVED" || rental.status === "PICKED_UP";
              const historyItems = historyByRental[rental.id] || [];
              return (
                <Fragment key={rental.id}>
                  <tr>
                    <td>{rental.id}</td>
                    <td>{rental.device?.name}</td>
                    <td>{rental.customerName}</td>
                    <td>{rental.startDate} → {rental.endDate}</td>
                    <td>{money(rental.rentalFee + rental.extensionFee)}</td>
                    <td>{money(rental.deposit)}</td>
                    <td>{STATUS_LABELS[rental.status] || rental.status}</td>
                    <td>
                      {rental.status === "RETURNED"
                        ? `Trả ${rental.returnedDate} · Trễ: ${money(rental.lateFee)} · Hư hỏng: ${money(rental.damageFee)} · Hoàn: ${money(rental.refundAmount)} · Thu thêm: ${money(rental.extraCharge)}`
                        : "—"}
                    </td>
                    <td className="actions-cell">
                      {rental.status === "RESERVED" && (
                        <button type="button" onClick={() => handlePickup(rental.id)}>
                          Nhận máy
                        </button>
                      )}
                      {canExtend && (
                        <button type="button" className="secondary" onClick={() => openExtend(rental)}>
                          Gia hạn ({rental.extensionCount}/2)
                        </button>
                      )}
                      {rental.status === "PICKED_UP" && (
                        <button type="button" onClick={() => openReturn(rental)}>
                          Trả máy
                        </button>
                      )}
                      <button type="button" className="secondary" onClick={() => toggleHistory(rental.id)}>
                        Lịch sử gia hạn
                      </button>
                    </td>
                  </tr>
                  {extendingId === rental.id && (
                    <tr>
                      <td colSpan={9}>
                        <div className="inline-panel">
                          <span>Gia hạn đơn #{rental.id} (hiện tại kết thúc {rental.endDate}):</span>
                          <input
                            type="date"
                            value={extendDate}
                            onChange={(e) => setExtendDate(e.target.value)}
                          />
                          <button type="button" onClick={() => submitExtend(rental.id)}>
                            Xác nhận gia hạn
                          </button>
                          <button type="button" className="secondary" onClick={() => setExtendingId(null)}>
                            Huỷ
                          </button>
                        </div>
                      </td>
                    </tr>
                  )}
                  {returningId === rental.id && (
                    <tr>
                      <td colSpan={9}>
                        <div className="inline-panel">
                          <span>Trả máy đơn #{rental.id} · Phí hư hỏng (VND):</span>
                          <input
                            type="number"
                            min="0"
                            step="1"
                            value={damageFeeInput}
                            onChange={(e) => setDamageFeeInput(e.target.value)}
                          />
                          <button type="button" onClick={() => submitReturn(rental.id)}>
                            Xác nhận trả máy
                          </button>
                          <button type="button" className="secondary" onClick={() => setReturningId(null)}>
                            Huỷ
                          </button>
                        </div>
                      </td>
                    </tr>
                  )}
                  {openHistoryId === rental.id && (
                    <tr>
                      <td colSpan={9}>
                        <div className="inline-panel">
                          <strong>Lịch sử gia hạn đơn #{rental.id}:</strong>
                          {historyItems.length === 0 ? (
                            <span>Chưa có bản ghi gia hạn nào trong cơ sở dữ liệu.</span>
                          ) : (
                            <ul className="history-list">
                              {historyItems.map((item) => (
                                <li key={item.id}>
                                  {item.extendedDate}: {item.previousEndDate} → {item.newEndDate} (+{item.addedDays} ngày, phí {money(item.fee)})
                                </li>
                              ))}
                            </ul>
                          )}
                        </div>
                      </td>
                    </tr>
                  )}
                </Fragment>
              );
            })}
          </tbody>
        </table>
      </div>

      <div className="card">
        <h3>Báo cáo trả máy</h3>
        <form className="filter-row" onSubmit={handleViewReport}>
          <label>
            Từ ngày{" "}
            <input
              type="date"
              value={reportRange.from}
              onChange={(e) => setReportRange({ ...reportRange, from: e.target.value })}
            />
          </label>
          <label>
            Đến ngày{" "}
            <input
              type="date"
              value={reportRange.to}
              onChange={(e) => setReportRange({ ...reportRange, to: e.target.value })}
            />
          </label>
          <button type="submit">Xem báo cáo</button>
        </form>
        {report && (
          <div className="report-grid">
            <div className="report-stat">
              <div className="label">Số đơn đã trả</div>
              <div className="value">{report.returnedCount}</div>
            </div>
            <div className="report-stat">
              <div className="label">Số đơn trả trễ</div>
              <div className="value">{report.lateCount}</div>
            </div>
            <div className="report-stat">
              <div className="label">Tỉ lệ trả trễ</div>
              <div className="value">{report.lateRate}%</div>
            </div>
            <div className="report-stat">
              <div className="label">Tổng doanh thu</div>
              <div className="value">{money(report.revenue)}</div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
