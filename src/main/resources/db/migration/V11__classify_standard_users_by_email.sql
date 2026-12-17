UPDATE users
SET role = CASE WHEN email LIKE '%@kletech.ac.in' THEN 'STUDENT' ELSE 'OTHERS' END,
    updated_at = CURRENT_TIMESTAMP
WHERE (role = 'STUDENT' AND email NOT LIKE '%@kletech.ac.in')
   OR (role = 'OTHERS' AND email LIKE '%@kletech.ac.in');
