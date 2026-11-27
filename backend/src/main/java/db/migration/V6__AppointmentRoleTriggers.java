package db.migration;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * Enforces NOT NULL identity columns, one booked appointment per slot, and
 * patient/doctor role checks. Role checks use a trigger on MySQL because CHECK
 * cannot subquery another table.
 */
public class V6__AppointmentRoleTriggers extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        String product = connection.getMetaData().getDatabaseProductName();
        boolean mysql = product != null && product.toLowerCase().contains("mysql");
        try (Statement statement = connection.createStatement()) {
            if (mysql) {
                hardenMysql(statement);
            } else {
                hardenH2(statement);
            }
        }
    }

    private void hardenMysql(Statement statement) throws SQLException {
        statement.execute("UPDATE users SET phone = '0000000000' WHERE phone IS NULL OR TRIM(phone) = ''");
        statement.execute("""
                ALTER TABLE users
                    MODIFY name VARCHAR(255) NOT NULL,
                    MODIFY role VARCHAR(255) NOT NULL,
                    MODIFY email VARCHAR(255) NOT NULL,
                    MODIFY password VARCHAR(255) NOT NULL,
                    MODIFY phone CHAR(10) NOT NULL
                """);
        statement.execute("ALTER TABLE appointments DROP FOREIGN KEY appointment_patient_fk");
        statement.execute("ALTER TABLE appointments DROP FOREIGN KEY appointment_doctor_fk");
        statement.execute("DELETE FROM appointments WHERE patient_id IS NULL OR doctor_id IS NULL OR time_slot_start IS NULL OR time_slot_end IS NULL");
        statement.execute("""
                ALTER TABLE appointments
                    MODIFY patient_id INT NOT NULL,
                    MODIFY doctor_id INT NOT NULL,
                    MODIFY time_slot_start DATETIME(6) NOT NULL,
                    MODIFY time_slot_end DATETIME(6) NOT NULL,
                    MODIFY status VARCHAR(255) NOT NULL
                """);
        statement.execute("""
                ALTER TABLE appointments
                    ADD CONSTRAINT appointment_patient_fk FOREIGN KEY (patient_id) REFERENCES users (user_id),
                    ADD CONSTRAINT appointment_doctor_fk FOREIGN KEY (doctor_id) REFERENCES users (user_id)
                """);
        statement.execute("""
                UPDATE appointments a
                JOIN availabilities v
                  ON v.doctor_id = a.doctor_id
                 AND v.time_slot_start = a.time_slot_start
                 AND v.time_slot_end = a.time_slot_end
                SET a.availability_id = v.availability_id
                WHERE a.availability_id IS NULL
                """);
        statement.execute("DELETE FROM availabilities WHERE doctor_id IS NULL OR time_slot_start IS NULL OR time_slot_end IS NULL");
        statement.execute("""
                ALTER TABLE availabilities
                    MODIFY doctor_id INT NOT NULL,
                    MODIFY time_slot_start DATETIME(6) NOT NULL,
                    MODIFY time_slot_end DATETIME(6) NOT NULL,
                    MODIFY is_available BOOLEAN NOT NULL DEFAULT TRUE
                """);
        statement.execute("""
                ALTER TABLE appointments
                    ADD COLUMN booked_slot_id INT
                        GENERATED ALWAYS AS (CASE WHEN status = 'BOOKED' THEN availability_id ELSE NULL END) STORED,
                    ADD CONSTRAINT uk_appointments_one_booked_slot UNIQUE (booked_slot_id)
                """);
        statement.execute("""
                CREATE TRIGGER trg_appointments_role_insert
                BEFORE INSERT ON appointments
                FOR EACH ROW
                BEGIN
                    IF (SELECT role FROM users WHERE user_id = NEW.patient_id) <> 'PATIENT' THEN
                        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'patient_id must reference a PATIENT';
                    END IF;
                    IF (SELECT role FROM users WHERE user_id = NEW.doctor_id) <> 'DOCTOR' THEN
                        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'doctor_id must reference a DOCTOR';
                    END IF;
                END
                """);
        statement.execute("""
                CREATE TRIGGER trg_appointments_role_update
                BEFORE UPDATE ON appointments
                FOR EACH ROW
                BEGIN
                    IF (SELECT role FROM users WHERE user_id = NEW.patient_id) <> 'PATIENT' THEN
                        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'patient_id must reference a PATIENT';
                    END IF;
                    IF (SELECT role FROM users WHERE user_id = NEW.doctor_id) <> 'DOCTOR' THEN
                        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'doctor_id must reference a DOCTOR';
                    END IF;
                END
                """);
    }

    private void hardenH2(Statement statement) throws SQLException {
        statement.execute("ALTER TABLE users ALTER COLUMN name SET NOT NULL");
        statement.execute("ALTER TABLE users ALTER COLUMN role SET NOT NULL");
        statement.execute("ALTER TABLE users ALTER COLUMN email SET NOT NULL");
        statement.execute("ALTER TABLE users ALTER COLUMN password SET NOT NULL");
        statement.execute("ALTER TABLE users ALTER COLUMN phone SET NOT NULL");
        statement.execute("ALTER TABLE appointments DROP CONSTRAINT appointment_patient_fk");
        statement.execute("ALTER TABLE appointments DROP CONSTRAINT appointment_doctor_fk");
        statement.execute("ALTER TABLE appointments ALTER COLUMN patient_id SET NOT NULL");
        statement.execute("ALTER TABLE appointments ALTER COLUMN doctor_id SET NOT NULL");
        statement.execute("ALTER TABLE appointments ALTER COLUMN time_slot_start SET NOT NULL");
        statement.execute("ALTER TABLE appointments ALTER COLUMN time_slot_end SET NOT NULL");
        statement.execute("ALTER TABLE appointments ALTER COLUMN status SET NOT NULL");
        statement.execute("ALTER TABLE appointments ADD CONSTRAINT appointment_patient_fk FOREIGN KEY (patient_id) REFERENCES users (user_id)");
        statement.execute("ALTER TABLE appointments ADD CONSTRAINT appointment_doctor_fk FOREIGN KEY (doctor_id) REFERENCES users (user_id)");
        statement.execute("ALTER TABLE availabilities ALTER COLUMN doctor_id SET NOT NULL");
        statement.execute("ALTER TABLE availabilities ALTER COLUMN time_slot_start SET NOT NULL");
        statement.execute("ALTER TABLE availabilities ALTER COLUMN time_slot_end SET NOT NULL");
        statement.execute("ALTER TABLE availabilities ALTER COLUMN is_available SET NOT NULL");
        statement.execute("ALTER TABLE appointments ADD COLUMN booked_slot_id INT GENERATED ALWAYS AS (CASE WHEN status = 'BOOKED' THEN availability_id ELSE NULL END)");
        statement.execute("CREATE UNIQUE INDEX uk_appointments_one_booked_slot ON appointments (booked_slot_id)");
    }
}
